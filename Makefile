TITLE := APEX STORE
VERSION := 0.1
TITLE_ID := APEX00001
CONTENT_ID := IV0000-APEX00001_00-APEXSTORE0000001

TOOLCHAIN := $(OO_PS4_TOOLCHAIN)
ifeq ($(strip $(TOOLCHAIN)),)
$(error OO_PS4_TOOLCHAIN is not set)
endif

CC = clang-18
CCX = clang++-18
LD = ld.lld-18
CDIR := linux
BUILD_DIR := build/ps4
PKGTOOL := $(TOOLCHAIN)/bin/$(CDIR)/PkgTool.Core
CREATE_FSELF := $(TOOLCHAIN)/bin/$(CDIR)/create-fself
CREATE_GP4 := $(TOOLCHAIN)/bin/$(CDIR)/create-gp4

SOURCES := $(wildcard src/*.cpp)
OBJECTS := $(patsubst src/%.cpp,$(BUILD_DIR)/%.o,$(SOURCES))
MODULES := sce_module/libc.prx sce_module/libSceFios2.prx
ARTWORK := sce_sys/apex_hero.bmp sce_sys/apex_action.bmp sce_sys/apex_adventure.bmp sce_sys/apex_sandbox.bmp sce_sys/apex_racing.bmp sce_sys/apex_font.bmp
GAME_ART := $(addsuffix .bmp,$(addprefix sce_sys/game_,gta rdr2 gow spiderman cyberpunk gt7 eldenring hogwarts lastofus forza re4 ghost))
GAME_COVER_SRC := $(wildcard assets/covers/*.bmp)
GAME_COVERS := $(patsubst assets/covers/%.bmp,sce_sys/cover_%.bmp,$(GAME_COVER_SRC))
PACKAGE_FILES := eboot.bin sce_sys/about/right.sprx sce_sys/param.sfo sce_sys/icon0.png sce_sys/games.tsv sce_sys/downloads.txt sce_sys/cacert.pem $(MODULES) $(ARTWORK) $(GAME_ART) $(GAME_COVERS)

LIBS := -lc -lkernel -lc++ -lpthread -lSceUserService -lSceVideoOut -lSceAudioOut -lScePad -lSceSysmodule -lSceFreeType -lSceNet -lSceSsl -lSceHttp -lSDL2
CFLAGS := --target=x86_64-pc-freebsd12-elf -fPIC -funwind-tables -c -isysroot $(TOOLCHAIN) -isystem $(TOOLCHAIN)/include
CXXFLAGS := $(CFLAGS) -std=c++17 -D_POSIX_C_SOURCE=200809L -include time.h -isystem $(TOOLCHAIN)/include/c++/v1
LDFLAGS := -m elf_x86_64 -pie --script $(TOOLCHAIN)/link.x --eh-frame-hdr -L$(TOOLCHAIN)/lib $(LIBS) $(TOOLCHAIN)/lib/crt1.o

.PHONY: all clean
all: $(CONTENT_ID).pkg

$(BUILD_DIR):
	mkdir -p $@

$(BUILD_DIR)/%.o: src/%.cpp | $(BUILD_DIR)
	$(CCX) $(CXXFLAGS) -o $@ $<

eboot.bin: $(OBJECTS)
	$(LD) -o $(BUILD_DIR)/apex_store.elf $(OBJECTS) $(LDFLAGS)
	$(CREATE_FSELF) -in=$(BUILD_DIR)/apex_store.elf -out=$(BUILD_DIR)/apex_store.oelf --eboot "eboot.bin" --paid 0x3800000000000011

sce_sys/about/right.sprx:
	mkdir -p sce_sys/about
	cp $(TOOLCHAIN)/samples/SDL2/sce_sys/about/right.sprx $@

sce_sys/icon0.png: assets/icon.svg
	mkdir -p sce_sys
	convert -background none $< -resize 512x512^ -gravity center -extent 512x512 PNG24:$@

sce_module/libc.prx:
	mkdir -p sce_module
	cp $(TOOLCHAIN)/samples/SDL2/sce_module/libc.prx $@

sce_module/libSceFios2.prx:
	mkdir -p sce_module
	cp $(TOOLCHAIN)/samples/SDL2/sce_module/libSceFios2.prx $@

sce_sys/games.tsv: catalog/games.tsv
	mkdir -p sce_sys
	cp $< $@

sce_sys/cover_%.bmp: assets/covers/%.bmp
	mkdir -p sce_sys
	cp $< $@

sce_sys/downloads.txt: catalog/downloads.txt
	mkdir -p sce_sys
	cp $< $@

sce_sys/cacert.pem: assets/cacert.pem
	mkdir -p sce_sys
	cp $< $@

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


sce_sys/apex_hero.bmp: assets/hero.svg
	mkdir -p sce_sys
	convert -background black $< -resize 1200x420! BMP3:$@

sce_sys/apex_action.bmp: assets/category_action.svg
	mkdir -p sce_sys
	convert -background black $< -resize 520x340! BMP3:$@

sce_sys/apex_adventure.bmp: assets/category_adventure.svg
	mkdir -p sce_sys
	convert -background black $< -resize 520x340! BMP3:$@

sce_sys/apex_sandbox.bmp: assets/category_sandbox.svg
	mkdir -p sce_sys
	convert -background black $< -resize 520x340! BMP3:$@

sce_sys/apex_racing.bmp: assets/category_racing.svg
	mkdir -p sce_sys
	convert -background black $< -resize 520x340! BMP3:$@

sce_sys/apex_font.bmp: assets/font_atlas.svg
	mkdir -p sce_sys
	convert -background black $< BMP3:$@


sce_sys/game_gta.bmp: assets/game_gta.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_rdr2.bmp: assets/game_rdr2.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_gow.bmp: assets/game_gow.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_spiderman.bmp: assets/game_spiderman.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_cyberpunk.bmp: assets/game_cyberpunk.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@


sce_sys/game_eldenring.bmp: assets/game_eldenring.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_hogwarts.bmp: assets/game_hogwarts.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_lastofus.bmp: assets/game_lastofus.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_forza.bmp: assets/game_forza.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_re4.bmp: assets/game_re4.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_ghost.bmp: assets/game_ghost.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

sce_sys/game_gt7.bmp: assets/game_gt7.jpg
	mkdir -p sce_sys
	convert $< -resize 1184x325^ -gravity center -extent 1184x325 BMP3:$@

pkg.gp4: $(PACKAGE_FILES)
	$(CREATE_GP4) -out $@ --content-id=$(CONTENT_ID) --files "$^"

$(CONTENT_ID).pkg: pkg.gp4
	$(PKGTOOL) pkg_build $< .

clean:
	rm -rf $(BUILD_DIR) eboot.bin pkg.gp4 $(CONTENT_ID).pkg sce_sys/param.sfo sce_sys/icon0.png sce_sys/games.tsv sce_sys/downloads.txt sce_sys/covers sce_sys/cover_*.bmp sce_sys/cacert.pem sce_sys/about/right.sprx sce_module $(ARTWORK) $(GAME_ART)
