#!/bin/bash
# Builds the tun2socks helper root mode runs (hev-socks5-tunnel, as an executable) with the Android NDK and
# stages it as app/src/main/jniLibs/<abi>/libhevsockstun.so. It is named lib*.so so the APK installer extracts
# it into the app's native library folder, where root can execute it.
#
#   NDK_HOME   Android NDK folder (GitHub runners set ANDROID_NDK_LATEST_HOME)
#   HEV_TAG    hev-socks5-tunnel release to build (default: the latest stable tag)
#   ABIS       space separated, default "arm64-v8a armeabi-v7a x86_64"
set -euo pipefail

# Default: the newest stable release tag (x.y.z) of hev-socks5-tunnel. Set HEV_TAG to pin one.
HEV_TAG="${HEV_TAG:-$(git ls-remote --tags --refs --sort=-v:refname https://github.com/heiher/hev-socks5-tunnel 2>/dev/null \
  | sed 's|.*refs/tags/||' | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$' | head -n1)}"
[ -n "$HEV_TAG" ] || { echo "Could not find the latest hev-socks5-tunnel tag; set HEV_TAG"; exit 1; }
echo "Building hev-socks5-tunnel $HEV_TAG"
ABIS="${ABIS:-arm64-v8a armeabi-v7a x86_64}"
NDK_HOME="${NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-}}}"
[ -d "$NDK_HOME" ] || { echo "Android NDK not found: set NDK_HOME"; exit 1; }

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --quiet --depth 1 --branch "$HEV_TAG" --recursive --shallow-submodules \
  https://github.com/heiher/hev-socks5-tunnel "$work/jni/hev-socks5-tunnel"

cat > "$work/jni/Android.mk" <<'MK'
TOP_PATH := $(call my-dir)/hev-socks5-tunnel

ifeq ($(filter $(modules-get-list),yaml),)
    include $(TOP_PATH)/third-part/yaml/Android.mk
endif
ifeq ($(filter $(modules-get-list),lwip),)
    include $(TOP_PATH)/third-part/lwip/Android.mk
endif
ifeq ($(filter $(modules-get-list),hev-task-system),)
    include $(TOP_PATH)/third-part/hev-task-system/Android.mk
endif

LOCAL_PATH := $(TOP_PATH)
SRCDIR := $(LOCAL_PATH)/src

include $(CLEAR_VARS)
include $(LOCAL_PATH)/build.mk
LOCAL_MODULE    := hevsockstun
LOCAL_SRC_FILES := $(patsubst $(SRCDIR)/%,src/%,$(SRCFILES))
LOCAL_C_INCLUDES := \
	$(LOCAL_PATH)/src \
	$(LOCAL_PATH)/src/misc \
	$(LOCAL_PATH)/src/core/include \
	$(LOCAL_PATH)/third-part/yaml/include \
	$(LOCAL_PATH)/third-part/lwip/src/include \
	$(LOCAL_PATH)/third-part/lwip/src/ports/include \
	$(LOCAL_PATH)/third-part/hev-task-system/include
LOCAL_CFLAGS += -DFD_SET_DEFINED -DSOCKLEN_T_DEFINED
LOCAL_CFLAGS += $(VERSION_CFLAGS)
ifeq ($(TARGET_ARCH_ABI),armeabi-v7a)
LOCAL_CFLAGS += -mfpu=neon
endif
LOCAL_STATIC_LIBRARIES := yaml lwip hev-task-system
LOCAL_LDFLAGS += -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384
include $(BUILD_EXECUTABLE)
MK

(cd "$work" && "$NDK_HOME/ndk-build" \
  NDK_PROJECT_PATH=. APP_BUILD_SCRIPT=jni/Android.mk "APP_ABI=$ABIS" APP_PLATFORM=android-26 \
  NDK_LIBS_OUT="$work/libs" NDK_OUT="$work/obj" \
  "APP_CFLAGS=-O3" "APP_LDFLAGS=-Wl,--build-id=none -Wl,--hash-style=gnu")

for abi in $ABIS; do
  mkdir -p "$root/app/src/main/jniLibs/$abi"
  cp "$work/libs/$abi/hevsockstun" "$root/app/src/main/jniLibs/$abi/libhevsockstun.so"
done
ls -l "$root"/app/src/main/jniLibs/*/libhevsockstun.so
