#pragma once
#include <cstdint>
#include <string>

namespace apex {

struct GoldHENBackup {
    uint32_t uid = 0;
    uint32_t ruid = 0;
    uint32_t rgid = 0;
    uint32_t groups = 0;
    uint64_t paid = 0;
    uint64_t caps[2] = {};
    void* prison = nullptr;
    void* cdir = nullptr;
    void* jdir = nullptr;
    void* rdir = nullptr;
};

struct InstallResult {
    bool success = false;
    int32_t taskId = -1;
    std::string message;
};

class PackageInstaller {
public:
    bool initialize();
    void shutdown();
    bool ready() const;
    const std::string& status() const;
    InstallResult installLocal(const std::string& path, const std::string& title);
    static bool validatePackage(const std::string& path);

private:
    GoldHENBackup backup_{};
    bool lifted_ = false;
    bool ready_ = false;
    void* bgftHeap_ = nullptr;
    int appInstModule_ = -1;
    int bgftModule_ = -1;
    std::string status_ = "Installer not initialized";
};

} // namespace apex
