#pragma once
#include <cstdint>
#include <string>

namespace apex {
struct DownloadResult {
    bool success = false;
    int httpStatus = 0;
    uint64_t bytesWritten = 0;
    std::string error;
};

// Downloads a single HTTPS resource to a temporary file, validates the HTTP
// response, then renames it into place. TLS certificate verification is left
// enabled; no permissive SSL callback is installed.
class Downloader {
public:
    DownloadResult downloadHttps(const std::string& url, const std::string& destination);
};
} // namespace apex
