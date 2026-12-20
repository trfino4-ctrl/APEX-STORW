#pragma once
#include <string>

namespace apex {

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
    bool lifted_ = false;
    bool ready_ = false;
    void* bgftHeap_ = nullptr;
    int appInstModule_ = -1;
    int bgftModule_ = -1;
    std::string status_ = "Installer not initialized";
};

} // namespace apex
