#include "downloader.hpp"
#include <orbis/Http.h>
#include <orbis/Net.h>
#include <orbis/Ssl.h>
#include <orbis/Sysmodule.h>
#include <cstdio>
#include <cstdlib>
#include <cerrno>
#include <cctype>
#include <sys/stat.h>
#include <string>
#include <unistd.h>
#include <vector>

// OpenOrbis currently declares these exports without their full ABI.
extern "C" int32_t lib_ssl_term(int32_t id) __asm__("sceSslTerm");
extern "C" int32_t lib_http_set_auto_redirect(int32_t id, int32_t enable) __asm__("sceHttpSetAutoRedirect");
extern "C" int32_t lib_http_set_recv_timeout(int32_t id, uint32_t usec) __asm__("sceHttpSetRecvTimeOut");
extern "C" int32_t lib_http_set_header_max(int32_t id, size_t size) __asm__("sceHttpSetResponseHeaderMaxSize");

namespace apex {
namespace {
constexpr int kNetPoolSize = 16 * 1024 * 1024;
constexpr size_t kSslPoolSize = 8 * 1024 * 1024;
constexpr size_t kHttpPoolSize = 16 * 1024 * 1024;
constexpr uint32_t kChunkSize = 256 * 1024;
constexpr int kMaxRedirects = 6;

struct PemData { const char* data; size_t size; };

struct HttpSession {
    int pool = -1;
    int http = -1;
    int ssl = -1;
    int templ = -1;
    int connection = -1;
    int request = -1;
    bool netReady = false;
    bool sslReady = false;
    bool httpReady = false;
    std::vector<std::string> caPem;
    std::vector<PemData> caRecords;
    std::vector<PemData*> caList;

    bool loadTrustStore() {
        FILE* file = std::fopen("/app0/sce_sys/cacert.pem", "rb");
        if (!file) return false;
        if (std::fseek(file, 0, SEEK_END) != 0) { std::fclose(file); return false; }
        const long fileSize = std::ftell(file);
        if (fileSize <= 0 || fileSize > 2 * 1024 * 1024 ||
            std::fseek(file, 0, SEEK_SET) != 0) {
            std::fclose(file);
            return false;
        }
        std::string bundle(static_cast<size_t>(fileSize), '\\0');
        const size_t read = std::fread(&bundle[0], 1, bundle.size(), file);
        std::fclose(file);
        if (read != bundle.size()) return false;

        const std::string beginMarker = "-----BEGIN CERTIFICATE-----";
        const std::string endMarker = "-----END CERTIFICATE-----";
        size_t cursor = 0;
        while ((cursor = bundle.find(beginMarker, cursor)) != std::string::npos) {
            const size_t end = bundle.find(endMarker, cursor);
            if (end == std::string::npos) break;
            size_t after = end + endMarker.size();
            while (after < bundle.size() && (bundle[after] == '\\r' || bundle[after] == '\\n'))
                ++after;
            caPem.emplace_back(bundle.substr(cursor, after - cursor));
            cursor = after;
        }
        if (caPem.empty()) return false;

        caRecords.reserve(caPem.size());
        for (const std::string& cert : caPem)
            caRecords.push_back({cert.c_str(), cert.size() + 1});
        caList.reserve(caRecords.size());
        for (PemData& cert : caRecords) caList.push_back(&cert);

        return sceHttpsLoadCert(http, static_cast<int32_t>(caList.size()),
                                caList.data(), nullptr, nullptr) >= 0;
    }

    void close() {
        if (request >= 0) sceHttpDeleteRequest(request);
        if (connection >= 0) sceHttpDeleteConnection(connection);
        if (templ >= 0) sceHttpDeleteTemplate(templ);
        if (httpReady) sceHttpTerm(http);
        if (sslReady) lib_ssl_term(ssl);
        if (pool >= 0) sceNetPoolDestroy(pool);
        if (netReady) sceNetTerm();
        request = connection = templ = http = ssl = pool = -1;
        httpReady = sslReady = netReady = false;
    }
    ~HttpSession() { close(); }
};

std::string trim(const std::string& value) {
    const size_t first = value.find_first_not_of(" \t\r\n");
    if (first == std::string::npos) return std::string();
    const size_t last = value.find_last_not_of(" \t\r\n");
    return value.substr(first, last - first + 1);
}

std::string responseHeader(char* headers, size_t size, const char* name) {
    if (!headers || !size) return std::string();
    const std::string block(headers, size);
    std::string wanted(name);
    for (char& ch : wanted) ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));

    size_t cursor = 0;
    while (cursor < block.size()) {
        size_t end = block.find('\n', cursor);
        if (end == std::string::npos) end = block.size();
        const std::string line = block.substr(cursor, end - cursor);
        const size_t colon = line.find(':');
        if (colon != std::string::npos) {
            std::string key = trim(line.substr(0, colon));
            for (char& ch : key) ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
            if (key == wanted) return trim(line.substr(colon + 1));
        }
        cursor = end + 1;
    }
    return std::string();
}

std::string redirectTarget(const std::string& base, const std::string& location) {
    const std::string target = trim(location);
    if (target.empty()) return std::string();
    if (target.compare(0, 8, "https://") == 0) return target;
    if (target.compare(0, 7, "http://") == 0) return std::string();
    if (target.compare(0, 2, "//") == 0) return "https:" + target;

    const size_t scheme = base.find("://");
    if (scheme == std::string::npos) return std::string();
    const size_t pathStart = base.find('/', scheme + 3);
    const std::string origin = pathStart == std::string::npos ? base : base.substr(0, pathStart);
    if (target[0] == '/') return origin + target;

    const size_t lastSlash = base.find_last_of('/');
    if (lastSlash == std::string::npos || lastSlash < scheme + 3) return base + "/" + target;
    return base.substr(0, lastSlash + 1) + target;
}

} // namespace

DownloadResult Downloader::downloadHttps(const std::string& url, const std::string& destination,
                                         const ProgressCallback& progress) {
    DownloadResult result;
    if (url.compare(0, 8, "https://") != 0 || destination.empty()) {
        result.error = "HTTPS URL and destination are required";
        return result;
    }

    if (::mkdir("/data/pkg", 0777) != 0 && errno != EEXIST) {
        result.error = "Could not create /data/pkg";
        return result;
    }

    HttpSession s;
    if (sceSysmoduleLoadModuleInternal(ORBIS_SYSMODULE_INTERNAL_NET) != 0 ||
        sceSysmoduleLoadModuleInternal(ORBIS_SYSMODULE_INTERNAL_SSL) != 0 ||
        sceSysmoduleLoadModuleInternal(ORBIS_SYSMODULE_INTERNAL_HTTP) != 0) {
        result.error = "Could not load network modules";
        return result;
    }
    if (sceNetInit() != 0) { result.error = "Network initialization failed"; return result; }
    s.netReady = true;
    s.pool = sceNetPoolCreate("APEX_STORE_NET", kNetPoolSize, 0);
    if (s.pool < 0) { result.error = "Network pool creation failed"; return result; }
    s.ssl = sceSslInit(kSslPoolSize);
    if (s.ssl < 0) { result.error = "SSL initialization failed"; return result; }
    s.sslReady = true;
    s.http = sceHttpInit(s.pool, s.ssl, kHttpPoolSize);
    if (s.http < 0) { result.error = "HTTP initialization failed"; return result; }
    s.httpReady = true;
    if (!s.loadTrustStore()) {
        result.error = "Could not load the bundled HTTPS certificate store";
        return result;
    }

    s.templ = sceHttpCreateTemplate(s.http, "APEX STORE/1.1", ORBIS_HTTP_VERSION_1_1, 0);
    if (s.templ < 0) { result.error = "HTTP template creation failed"; return result; }
    (void)lib_http_set_auto_redirect(s.templ, 0);
    (void)lib_http_set_header_max(s.templ, 64 * 1024);

    std::string currentUrl = url;
    for (int redirects = 0; ; ++redirects) {
        s.connection = sceHttpCreateConnectionWithURL(s.templ, currentUrl.c_str(), 1);
        if (s.connection < 0) { result.error = "HTTPS connection creation failed"; return result; }

        s.request = sceHttpCreateRequestWithURL(s.connection, ORBIS_METHOD_GET, currentUrl.c_str(), 0);
        if (s.request < 0) { result.error = "HTTPS request creation failed"; return result; }
        (void)lib_http_set_auto_redirect(s.request, 0);
        (void)lib_http_set_recv_timeout(s.request, 120u * 1000000u);

        if (sceHttpSendRequest(s.request, nullptr, 0) < 0) {
            result.error = "HTTP request failed";
            return result;
        }
        if (sceHttpGetStatusCode(s.request, &result.httpStatus) < 0) {
            result.error = "Could not read HTTP response status";
            return result;
        }

        if (result.httpStatus >= 300 && result.httpStatus < 400) {
            char* headers = nullptr;
            size_t headerSize = 0;
            std::string location;
            if (sceHttpGetAllResponseHeaders(s.request, &headers, &headerSize) >= 0)
                location = responseHeader(headers, headerSize, "Location");
            const std::string nextUrl = redirectTarget(currentUrl, location);

            sceHttpDeleteRequest(s.request);
            sceHttpDeleteConnection(s.connection);
            s.request = s.connection = -1;

            if (redirects >= kMaxRedirects) {
                result.error = "Too many HTTPS redirects";
                return result;
            }
            if (nextUrl.empty()) {
                result.error = "Server redirected without a supported HTTPS Location";
                return result;
            }
            currentUrl = nextUrl;
            continue;
        }

        if (result.httpStatus != 200) {
            result.error = "Server returned HTTP status " + std::to_string(result.httpStatus);
            return result;
        }
        break;
    }

    int lengthType = ORBIS_HTTP_CONTENTLEN_NOT_FOUND;
    size_t contentLength = 0;
    const bool hasLength = sceHttpGetResponseContentLength(s.request, &lengthType, &contentLength) == 0 &&
                           lengthType == ORBIS_HTTP_CONTENTLEN_EXIST;

    const std::string temporary = destination + ".part";
    FILE* file = std::fopen(temporary.c_str(), "wb");
    if (!file) { result.error = "Could not create destination file"; return result; }

    char* buffer = static_cast<char*>(std::malloc(kChunkSize));
    if (!buffer) {
        std::fclose(file);
        std::remove(temporary.c_str());
        result.error = "Not enough memory for download buffer";
        return result;
    }

    bool writeOk = true;
    for (;;) {
        const int received = sceHttpReadData(s.request, buffer, kChunkSize);
        if (received < 0) { result.error = "Network read failed"; writeOk = false; break; }
        if (received == 0) break;

        const size_t written = std::fwrite(buffer, 1, static_cast<size_t>(received), file);
        result.bytesWritten += written;
        if (written != static_cast<size_t>(received)) {
            result.error = "Disk write failed";
            writeOk = false;
            break;
        }
        if (progress && !progress(result.bytesWritten, hasLength ? contentLength : 0)) {
            result.error = "Download cancelled";
            writeOk = false;
            break;
        }
    }

    std::free(buffer);
    if (std::fflush(file) != 0) { result.error = "Could not flush downloaded data"; writeOk = false; }
    if (std::fclose(file) != 0) { result.error = "Could not close downloaded file"; writeOk = false; }

    if (writeOk && result.bytesWritten > 0 && (!hasLength || result.bytesWritten == contentLength)) {
        if (std::rename(temporary.c_str(), destination.c_str()) == 0) {
            result.success = true;
            return result;
        }
        result.error = "Could not finalize downloaded file";
    } else if (writeOk) {
        result.error = "Downloaded file is empty or incomplete";
    }
    std::remove(temporary.c_str());
    return result;
}
} // namespace apex
