TITLE := APEX PS4 Platform Foundation Test (not Payback 3)
VERSION := 01.00
TITLE_ID := PB3TEST01
CONTENT_ID := IV0000-PB3TEST01_00-APEXPB3PORTTEST1

TOOLCHAIN := $(OO_PS4_TOOLCHAIN)
ifeq ($(strip $(TOOLCHAIN)),)
$(error OO_PS4_TOOLCHAIN is not set)
endif

PKG_BIN := $(TOOLCHAIN)/bin/linux
CCX := clang++
LD := ld.lld
BUILD_DIR := build/ps4
PKGTOOL := $(PKG_BIN)/PkgTool.Core
CREATE_FSELF := $(PKG_BIN)/create-fself
CREATE_GP4 := $(PKG_BIN)/create-gp4

CXXFLAGS := --target=x86_64-pc-freebsd12-elf -fPIC -funwind-tables -c -isysroot $(TOOLCHAIN) -isystem $(TOOLCHAIN)/include -isystem $(TOOLCHAIN)/include/SDL2 -isystem $(TOOLCHAIN)/include/c++/v1 -std=c++17
LIBS := -lc -lkernel -lc++ -lSceUserService -lSceVideoOut -lSceAudioOut -lScePad -lSceSysmodule -lSceFreeType -lSDL2
LDFLAGS := -m elf_x86_64 -pie --script $(TOOLCHAIN)/link.x --eh-frame-hdr -L$(TOOLCHAIN)/lib $(LIBS) $(TOOLCHAIN)/lib/crt1.o

SOURCES := main.cpp sdl_runtime.cpp
OBJECTS := $(addprefix $(BUILD_DIR)/,$(SOURCES:.cpp=.o))

.PHONY: all clean validate
all: $(CONTENT_ID).pkg

$(BUILD_DIR):
	mkdir -p $@

$(BUILD_DIR)/%.o: %.cpp platform.hpp | $(BUILD_DIR)
	$(CCX) $(CXXFLAGS) -o $@ $<

eboot.bin: $(OBJECTS)
	$(LD) -o $(BUILD_DIR)/apex_ps4_runtime_test.elf $^ $(LDFLAGS)
	$(CREATE_FSELF) -in=$(BUILD_DIR)/apex_ps4_runtime_test.elf -out=$(BUILD_DIR)/apex_ps4_runtime_test.oelf --eboot eboot.bin --paid 0x3800000000000011

sce_sys/param.sfo: Makefile
	mkdir -p sce_sys
	$(PKGTOOL) sfo_new $@
	$(PKGTOOL) sfo_setentry $@ APP_TYPE --type Integer --maxsize 4 --value 1
	$(PKGTOOL) sfo_setentry $@ APP_VER --type Utf8 --maxsize 8 --value '$(VERSION)'
	$(PKGTOOL) sfo_setentry $@ ATTRIBUTE --type Integer --maxsize 4 --value 0
	$(PKGTOOL) sfo_setentry $@ CATEGORY --type Utf8 --maxsize 4 --value 'gd'
	$(PKGTOOL) sfo_setentry $@ CONTENT_ID --type Utf8 --maxsize 48 --value '$(CONTENT_ID)'
	$(PKGTOOL) sfo_setentry $@ DOWNLOAD_DATA_SIZE --type Integer --maxsize 4 --value 0
	$(PKGTOOL) sfo_setentry $@ SYSTEM_VER --type Integer --maxsize 4 --value 0
	$(PKGTOOL) sfo_setentry $@ TITLE --type Utf8 --maxsize 128 --value '$(TITLE)'
	$(PKGTOOL) sfo_setentry $@ TITLE_ID --type Utf8 --maxsize 12 --value '$(TITLE_ID)'
	$(PKGTOOL) sfo_setentry $@ VERSION --type Utf8 --maxsize 8 --value '$(VERSION)'

sce_sys/icon0.png: make_icon.py
	mkdir -p sce_sys
	python3 make_icon.py $@

sce_module/libc.prx:
	mkdir -p sce_module
	cp $(TOOLCHAIN)/samples/SDL2/sce_module/libc.prx $@

sce_module/libSceFios2.prx:
	mkdir -p sce_module
	cp $(TOOLCHAIN)/samples/SDL2/sce_module/libSceFios2.prx $@

sce_sys/about/right.sprx:
	mkdir -p sce_sys/about
	cp $(TOOLCHAIN)/samples/SDL2/sce_sys/about/right.sprx $@

pkg.gp4: eboot.bin sce_sys/param.sfo sce_sys/icon0.png sce_sys/about/right.sprx sce_module/libc.prx sce_module/libSceFios2.prx
	$(CREATE_GP4) -out $@ --content-id=$(CONTENT_ID) --files "$^"

$(CONTENT_ID).pkg: pkg.gp4
	$(PKGTOOL) pkg_build $< .
	@test -s $@

validate: $(CONTENT_ID).pkg
	python3 validate_pkg.py $<

clean:
	rm -rf $(BUILD_DIR) eboot.bin pkg.gp4 $(CONTENT_ID).pkg sce_sys/param.sfo sce_sys/icon0.png sce_sys/about sce_module
