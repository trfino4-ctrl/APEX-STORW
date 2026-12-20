#pragma once
#include <cstdint>
#include <functional>
#include <string>

namespace apex {
struct DownloadResult {
    bool success = false;
    int httpStatus = 0;
    uint64_t bytesWritten = 0;
    std::string error;
};

using ProgressCallback = std::function<bool(uint64_t, uint64_t)>;

// Downloads a single HTTPS resource to a temporary file, validates the HTTP
// response, then renames it into place. TLS certificate verification is left
// enabled; no permissive SSL callback is installed.
class Downloader {
public:
    DownloadResult downloadHttps(const std::string& url, const std::string& destination,
                                 const ProgressCallback& progress = ProgressCallback());
};
} // namespace apex
