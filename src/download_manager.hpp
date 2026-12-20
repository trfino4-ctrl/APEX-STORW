#pragma once
#include "installer.hpp"

#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>

namespace apex {

enum class DownloadState {
    Idle,
    Connecting,
    Downloading,
    Installing,
    Downloaded,
    Complete,
    Failed,
    Cancelled
};

struct DownloadSnapshot {
    DownloadState state = DownloadState::Idle;
    std::string message = "NO DOWNLOAD ACTIVE";
    uint64_t done = 0;
    uint64_t total = 0;
};

class DownloadManager {
public:
    explicit DownloadManager(PackageInstaller& installer);
    ~DownloadManager();

    bool start(const std::string& gameId, const std::string& title, const std::string& url);
    DownloadSnapshot snapshot() const;
    void shutdown();

private:
    void run(std::string gameId, std::string title, std::string url);
    void update(DownloadState state, const std::string& message,
                uint64_t done = 0, uint64_t total = 0);

    PackageInstaller& installer_;
    mutable std::mutex mutex_;
    std::thread worker_;
    std::atomic<bool> cancel_{false};
    bool active_ = false;
    DownloadSnapshot snapshot_;
};

} // namespace apex
