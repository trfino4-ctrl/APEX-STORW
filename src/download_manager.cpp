#include "download_manager.hpp"
#include "downloader.hpp"

#include <cstdio>
#include <string>

namespace apex {
namespace {

bool safeGameKey(const std::string& value) {
    if (value.empty() || value.size() > 48) return false;
    for (unsigned char c : value) {
        const bool ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
                        (c >= '0' && c <= '9') || c == '_' || c == '-';
        if (!ok) return false;
    }
    return true;
}

} // namespace

DownloadManager::DownloadManager(PackageInstaller& installer) : installer_(installer) {}

DownloadManager::~DownloadManager() { shutdown(); }

bool DownloadManager::start(const std::string& gameId, const std::string& title, const std::string& url) {
    if (!safeGameKey(gameId) || title.empty() || url.compare(0, 8, "https://") != 0)
        return false;

    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (active_) return false;
    }
    if (worker_.joinable()) worker_.join();

    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (active_) return false;
        active_ = true;
        snapshot_ = DownloadSnapshot{};
        snapshot_.state = DownloadState::Connecting;
        snapshot_.message = "CONNECTING TO PKG SERVER...";
    }
    cancel_.store(false);
    worker_ = std::thread(&DownloadManager::run, this, gameId, title, url);
    return true;
}

void DownloadManager::update(DownloadState state, const std::string& message,
                             uint64_t done, uint64_t total) {
    std::lock_guard<std::mutex> lock(mutex_);
    snapshot_.state = state;
    snapshot_.message = message;
    snapshot_.done = done;
    snapshot_.total = total;
}

DownloadSnapshot DownloadManager::snapshot() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return snapshot_;
}

void DownloadManager::run(std::string gameId, std::string title, std::string url) {
    const std::string destination = "/data/pkg/" + gameId + ".pkg";
    update(DownloadState::Connecting, "CONNECTING TO PKG SERVER...");
    Downloader downloader;
    const DownloadResult downloaded = downloader.downloadHttps(
        url, destination,
        [this](uint64_t done, uint64_t total) {
            update(DownloadState::Downloading, "DOWNLOADING PKG...", done, total);
            return !cancel_.load();
        });

    if (cancel_.load()) {
        update(DownloadState::Cancelled, "DOWNLOAD CANCELLED");
    } else if (!downloaded.success) {
        update(DownloadState::Failed, "DOWNLOAD FAILED: " + downloaded.error,
               downloaded.bytesWritten, 0);
    } else if (!PackageInstaller::validatePackage(destination)) {
        std::remove(destination.c_str());
        update(DownloadState::Failed, "SERVER DID NOT RETURN A PS4 PKG - FILE REMOVED",
               downloaded.bytesWritten, downloaded.bytesWritten);
    } else if (!installer_.ready()) {
        std::string message = "PKG SAVED TO /DATA/PKG - MANUAL INSTALL REQUIRED";
        if (!installer_.status().empty()) message += " - " + installer_.status();
        update(DownloadState::Downloaded, message, downloaded.bytesWritten, downloaded.bytesWritten);
    } else {
        update(DownloadState::Installing, "SENDING PKG TO PS4 INSTALL SERVICE...",
               downloaded.bytesWritten, downloaded.bytesWritten);
        const InstallResult installed = installer_.installLocal(destination, title);
        if (installed.success) {
            update(DownloadState::Complete, installed.message,
                   downloaded.bytesWritten, downloaded.bytesWritten);
        } else {
            update(DownloadState::Downloaded, "PKG SAVED TO /DATA/PKG - " + installed.message,
                   downloaded.bytesWritten, downloaded.bytesWritten);
        }
    }

    std::lock_guard<std::mutex> lock(mutex_);
    active_ = false;
}

void DownloadManager::shutdown() {
    cancel_.store(true);
    if (worker_.joinable()) worker_.join();
    std::lock_guard<std::mutex> lock(mutex_);
    active_ = false;
}

} // namespace apex
