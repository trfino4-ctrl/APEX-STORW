#include "installer.hpp"

#include <orbis/Sysmodule.h>
#include <orbis/UserService.h>
#include <orbis/_types/bgft.h>
#include <orbis/libkernel.h>

#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>

// GoldHEN Plugins SDK syscall wrapper. On FreeBSD the syscall number is the
// first argument (RDI); the kernel ABI uses R10 for the fourth argument.
asm(
    ".att_syntax prefix\n"
    ".globl orbis_syscall\n"
    "orbis_syscall:\n"
    "  movq $0, %rax\n"
    "  movq %rcx, %r10\n"
    "  syscall\n"
    "  jb 1f\n"
    "  retq\n"
    "1:\n"
    "  movq $-1, %rax\n"
    "  retq\n"
);
extern "C" long orbis_syscall(int number, ...);

namespace apex {
namespace {

constexpr uint64_t kGoldHENVersionCommand = 0;
constexpr uint64_t kGoldHENJailbreakCommand = 2;
constexpr uint64_t kGoldHENUnjailbreakCommand = 3;
constexpr int kSigSys = 12; // FreeBSD PS4 kernel SIGSYS

struct FreeBsdSigaction {
    void (*handler)(int);
    int flags;
    uint32_t mask[4];
};
extern "C" int fbsd_sigaction(int, const FreeBsdSigaction*, FreeBsdSigaction*) __asm__("sigaction");

struct JailbreakBackup {
    uint32_t uid;
    uint32_t ruid;
    uint32_t rgid;
    uint32_t groups;
    uint64_t paid;
    uint64_t caps[2];
    void* prison;
    void* cdir;
    void* jdir;
    void* rdir;
};

class IgnoreSigSys {
public:
    IgnoreSigSys() {
        FreeBsdSigaction ignore{};
        ignore.handler = reinterpret_cast<void (*)(int)>(1);
        saved_ = fbsd_sigaction(kSigSys, &ignore, &old_) == 0;
    }
    ~IgnoreSigSys() {
        if (saved_) fbsd_sigaction(kSigSys, &old_, nullptr);
    }
private:
    FreeBsdSigaction old_{};
    bool saved_ = false;
};

long goldhenCommand(uint64_t command, void* data) {
    IgnoreSigSys guard;
    return orbis_syscall(500, command, data);
}

struct BgftParameters {
    int32_t userId;
    int32_t entitlementType;
    const char* id;
    const char* contentUrl;
    const char* contentExUrl;
    const char* contentName;
    const char* iconPath;
    const char* skuId;
    uint32_t option;
    const char* playgoScenarioId;
    const char* releaseDate;
    const char* packageType;
    const char* packageSubType;
    uint64_t packageSize;
};

struct BgftStorageParameters {
    BgftParameters params;
    uint32_t slot;
};

static_assert(sizeof(BgftParameters) == 104, "Unexpected BGFT parameter ABI");
static_assert(offsetof(BgftParameters, packageSize) == 96, "Unexpected BGFT packageSize offset");
static_assert(sizeof(BgftStorageParameters) == 112, "Unexpected BGFT storage parameter ABI");

using AppInstInitFn = int32_t (*)();
using BgftInitFn = int32_t (*)(OrbisBgftInitParams*);
using RegisterStorageFn = int32_t (*)(BgftStorageParameters*, int32_t*);
using StartTaskFn = int32_t (*)(int32_t);

int loadSystemLibrary(const char* path) {
    const int32_t handle = static_cast<int32_t>(
        sceKernelLoadStartModule(path, 0, nullptr, 0, nullptr, nullptr));
    return handle < 0 ? -1 : handle;
}

template <typename T>
bool resolveSymbol(int module, const char* name, T& function) {
    void* address = nullptr;
    if (module < 0 || sceKernelDlsym(module, name, &address) < 0 || !address)
        return false;
    function = reinterpret_cast<T>(address);
    return true;
}

std::string errorCode(int32_t value) {
    char text[20];
    std::snprintf(text, sizeof(text), "0x%08X", static_cast<unsigned>(value));
    return text;
}

} // namespace

bool PackageInstaller::validatePackage(const std::string& path) {
    FILE* file = std::fopen(path.c_str(), "rb");
    if (!file) return false;
    unsigned char header[4] = {};
    const size_t count = std::fread(header, 1, sizeof(header), file);
    std::fclose(file);
    return count == sizeof(header) &&
           header[0] == 0x7f && header[1] == 'C' &&
           header[2] == 'N' && header[3] == 'T';
}

bool PackageInstaller::initialize() {
    if (ready_) return true;

    // GoldHEN 2.3+ exposes the Plugins SDK command interface (syscall 500).
    // If it is unavailable, keep browsing/downloading available and leave the
    // finished PKG in /data/pkg for the console's Package Installer.
    if (sceKernelIsInSandbox() != 0) {
        const long version = goldhenCommand(kGoldHENVersionCommand, nullptr);
        if (version <= 0 || version == 0xffffffffL) {
            status_ = "GoldHEN SDK unavailable; downloaded PKGs can be installed manually";
            return false;
        }
        const long rc = goldhenCommand(kGoldHENJailbreakCommand, &backup_);
        if (rc != 0 || sceKernelIsInSandbox() != 0) {
            status_ = "GoldHEN could not grant installer access";
            return false;
        }
        lifted_ = true;
    }

    (void)sceSysmoduleLoadModuleInternal(ORBIS_SYSMODULE_INTERNAL_APP_INST_UTIL);
    (void)sceSysmoduleLoadModuleInternal(ORBIS_SYSMODULE_INTERNAL_BGFT);

    appInstModule_ = loadSystemLibrary("/system/common/lib/libSceAppInstUtil.sprx");
    bgftModule_ = loadSystemLibrary("/system/common/lib/libSceBgft.sprx");
    if (appInstModule_ < 0 || bgftModule_ < 0) {
        status_ = "Console install service could not be loaded";
        return false;
    }

    AppInstInitFn appInstInitialize = nullptr;
    BgftInitFn bgftInitialize = nullptr;
    RegisterStorageFn registerStorage = nullptr;
    StartTaskFn startTask = nullptr;
    if (!resolveSymbol(appInstModule_, "sceAppInstUtilInitialize", appInstInitialize) ||
        !resolveSymbol(bgftModule_, "sceBgftServiceIntInit", bgftInitialize) ||
        !resolveSymbol(bgftModule_, "sceBgftServiceIntDownloadRegisterTaskByStorageEx", registerStorage) ||
        !resolveSymbol(bgftModule_, "sceBgftServiceDownloadStartTask", startTask)) {
        status_ = "Required BGFT installer functions are missing";
        return false;
    }

    const int32_t appRc = appInstInitialize();
    if (appRc < 0) {
        status_ = "App install service initialization failed (" + errorCode(appRc) + ")";
        return false;
    }

    bgftHeap_ = std::calloc(1, 0x100000);
    if (!bgftHeap_) {
        status_ = "Not enough memory to initialize BGFT";
        return false;
    }
    OrbisBgftInitParams params{};
    params.heap = bgftHeap_;
    params.heapSize = 0x100000;
    const int32_t bgftRc = bgftInitialize(&params);
    if (bgftRc < 0 && bgftRc != static_cast<int32_t>(0x80990001)) {
        status_ = "BGFT initialization failed (" + errorCode(bgftRc) + ")";
        return false;
    }

    ready_ = true;
    status_ = "GoldHEN installer ready";
    return true;
}

InstallResult PackageInstaller::installLocal(const std::string& path, const std::string& title) {
    InstallResult result;
    if (!ready_) {
        result.message = status_.empty() ? "GoldHEN installer is not available" : status_;
        return result;
    }
    if (!validatePackage(path)) {
        result.message = "File is not a valid PS4 PKG; file kept";
        return result;
    }

    int32_t userId = -1;
    const int32_t userRc = sceUserServiceGetForegroundUser(&userId);
    if (userRc < 0 || userId < 0) {
        result.message = "Could not identify the active PS4 user (" + errorCode(userRc) + ")";
        return result;
    }

    // BGFT expects the physical /user/data alias rather than the app's /data alias.
    std::string storagePath = path;
    if (storagePath.compare(0, 6, "/data/") == 0)
        storagePath = "/user/data/" + storagePath.substr(6);

    BgftStorageParameters parameters{};
    parameters.params.userId = userId;
    parameters.params.entitlementType = 5;
    parameters.params.id = "";
    parameters.params.contentUrl = storagePath.c_str();
    parameters.params.contentName = title.c_str();
    parameters.params.iconPath = "/update/fakepic.png";
    parameters.params.playgoScenarioId = "0";
    parameters.params.option = 0x10000; // disable CDN query parameters
    parameters.slot = 0;

    // Resolve again from the loaded module; these exports remain valid for the
    // lifetime of the loaded BGFT module.
    RegisterStorageFn registerStorage = nullptr;
    StartTaskFn startTask = nullptr;
    if (!resolveSymbol(bgftModule_, "sceBgftServiceIntDownloadRegisterTaskByStorageEx", registerStorage) ||
        !resolveSymbol(bgftModule_, "sceBgftServiceDownloadStartTask", startTask)) {
        result.message = "BGFT installer functions became unavailable";
        return result;
    }

    int32_t taskId = -1;
    int32_t rc = registerStorage(&parameters, &taskId);
    if (rc == static_cast<int32_t>(0x80990086)) {
        result.message = "PS4 already has a failed or active install task; check Notifications > Downloads";
        return result;
    }
    if (rc == static_cast<int32_t>(0x80990088) || rc == static_cast<int32_t>(0x80990015)) {
        result.message = "This package is already installed or being installed";
        return result;
    }
    if (rc < 0 || taskId < 0) {
        result.message = "PS4 rejected the package (" + errorCode(rc) + "); PKG kept in /data/pkg";
        return result;
    }

    rc = startTask(taskId);
    if (rc < 0) {
        result.message = "PS4 could not start installation (" + errorCode(rc) + "); PKG kept in /data/pkg";
        return result;
    }

    result.success = true;
    result.taskId = taskId;
    result.message = "INSTALL STARTED - CHECK NOTIFICATIONS / DOWNLOADS";
    return result;
}

bool PackageInstaller::ready() const { return ready_; }
const std::string& PackageInstaller::status() const { return status_; }

void PackageInstaller::shutdown() {
    ready_ = false;
    if (bgftHeap_) {
        std::free(bgftHeap_);
        bgftHeap_ = nullptr;
    }
    if (lifted_) {
        (void)goldhenCommand(kGoldHENUnjailbreakCommand, &backup_);
        lifted_ = false;
    }
}

} // namespace apex
