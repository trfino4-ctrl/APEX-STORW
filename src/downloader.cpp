#include "downloader.hpp"
#include <orbis/Http.h>
#include <orbis/Net.h>
#include <orbis/Ssl.h>
#include <orbis/Sysmodule.h>
#include <cstdio>
#include <cstdlib>
#include <cerrno>
#include <sys/stat.h>
#include <string>
#include <unistd.h>

namespace apex {
namespace {
constexpr int kNetPoolSize = 512 * 1024;
constexpr size_t kSslPoolSize = SSL_POOLSIZE;
constexpr size_t kHttpPoolSize = LIBHTTP_POOLSIZE;
constexpr uint32_t kChunkSize = 256 * 1024;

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

    void close() {
        if (request >= 0) sceHttpDeleteRequest(request);
        if (connection >= 0) sceHttpDeleteConnection(connection);
        if (templ >= 0) sceHttpDeleteTemplate(templ);
        if (httpReady) sceHttpTerm(http);
        if (sslReady) sceSslTerm();
        if (pool >= 0) sceNetPoolDestroy(pool);
        if (netReady) sceNetTerm();
        request = connection = templ = http = ssl = pool = -1;
        httpReady = sslReady = netReady = false;
    }
    ~HttpSession() { close(); }
};
}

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

    s.templ = sceHttpCreateTemplate(s.http, "APEX STORE/1.0", ORBIS_HTTP_VERSION_1_1, 0);
    if (s.templ < 0) { result.error = "HTTP template creation failed"; return result; }
    s.connection = sceHttpCreateConnectionWithURL(s.templ, url.c_str(), 1);
    if (s.connection < 0) { result.error = "HTTPS connection creation failed"; return result; }
    s.request = sceHttpCreateRequestWithURL(s.connection, ORBIS_METHOD_GET, url.c_str(), 0);
    if (s.request < 0) { result.error = "HTTP request creation failed"; return result; }
    if (sceHttpSendRequest(s.request, nullptr, 0) < 0) {
        result.error = "HTTP request failed";
        return result;
    }

    if (sceHttpGetStatusCode(s.request, &result.httpStatus) < 0 ||
        result.httpStatus != 200) {
        result.error = "Server returned HTTP status " + std::to_string(result.httpStatus);
        return result;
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
    bool cancelled = false;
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
            cancelled = true;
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
