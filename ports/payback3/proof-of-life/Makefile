TITLE := APEX Payback 3 Port Test
VERSION := 0.1
TITLE_ID := PB3TEST01
CONTENT_ID := IV0000-PB3TEST01_00-APEXPB3PORTTEST

TOOLCHAIN := $(OO_PS4_TOOLCHAIN)
ifeq ($(strip $(TOOLCHAIN)),)
$(error OO_PS4_TOOLCHAIN is not set)
endif

CCX := clang++-18
LD := ld.lld-18
BUILD_DIR := build/ps4
PKGTOOL := $(TOOLCHAIN)/bin/linux/PkgTool.Core
CREATE_FSELF := $(TOOLCHAIN)/bin/linux/create-fself
CREATE_GP4 := $(TOOLCHAIN)/bin/linux/create-gp4

CXXFLAGS := --target=x86_64-pc-freebsd12-elf -fPIC -funwind-tables -c -isysroot $(TOOLCHAIN) -isystem $(TOOLCHAIN)/include -std=c++17 -isystem $(TOOLCHAIN)/include/c++/v1
LIBS := -lc -lkernel -lc++ -lpthread -lSceUserService -lSceVideoOut -lScePad -lSceSysmodule -lSDL2
LDFLAGS := -m elf_x86_64 -pie --script $(TOOLCHAIN)/link.x -L$(TOOLCHAIN)/lib $(LIBS) $(TOOLCHAIN)/lib/crt1.o

.PHONY: all clean
all: $(CONTENT_ID).pkg

$(BUILD_DIR):
	mkdir -p $@

$(BUILD_DIR)/main.o: main.cpp | $(BUILD_DIR)
	$(CCX) $(CXXFLAGS) -o $@ $<

eboot.bin: $(BUILD_DIR)/main.o
	$(LD) -o $(BUILD_DIR)/payback3_port_test.elf $< $(LDFLAGS)
	$(CREATE_FSELF) -in=$(BUILD_DIR)/payback3_port_test.elf -out=$(BUILD_DIR)/payback3_port_test.oelf --eboot eboot.bin --paid 0x3800000000000011

sce_sys/param.sfo: Makefile
	mkdir -p sce_sys
	$(PKGTOOL) sfo_new $@
	$(PKGTOOL) sfo_setentry $@ APP_TYPE --type Integer --maxsize 4 --value 1
	$(PKGTOOL) sfo_setentry $@ APP_VER --type Utf8 --maxsize 8 --value '$(VERSION)'
	$(PKGTOOL) sfo_setentry $@ CATEGORY --type Utf8 --maxsize 4 --value 'gd'
	$(PKGTOOL) sfo_setentry $@ CONTENT_ID --type Utf8 --maxsize 48 --value '$(CONTENT_ID)'
	$(PKGTOOL) sfo_setentry $@ TITLE --type Utf8 --maxsize 128 --value '$(TITLE)'
	$(PKGTOOL) sfo_setentry $@ TITLE_ID --type Utf8 --maxsize 12 --value '$(TITLE_ID)'
	$(PKGTOOL) sfo_setentry $@ VERSION --type Utf8 --maxsize 8 --value '$(VERSION)'

sce_module/libc.prx:
	mkdir -p sce_module
	cp $(TOOLCHAIN)/samples/SDL2/sce_module/libc.prx $@

sce_module/libSceFios2.prx:
	mkdir -p sce_module
	cp $(TOOLCHAIN)/samples/SDL2/sce_module/libSceFios2.prx $@

sce_sys/about/right.sprx:
	mkdir -p sce_sys/about
	cp $(TOOLCHAIN)/samples/SDL2/sce_sys/about/right.sprx $@

pkg.gp4: eboot.bin sce_sys/param.sfo sce_module/libc.prx sce_module/libSceFios2.prx sce_sys/about/right.sprx
	$(CREATE_GP4) -out $@ --content-id=$(CONTENT_ID) --files "$^"

$(CONTENT_ID).pkg: pkg.gp4
	$(PKGTOOL) pkg_build $< .

clean:
	rm -rf $(BUILD_DIR) eboot.bin pkg.gp4 $(CONTENT_ID).pkg sce_sys/param.sfo sce_sys/about/right.sprx sce_module
