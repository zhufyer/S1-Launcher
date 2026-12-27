# Bundled driver (not in git, built into the APK)
app/src/main/assets/s1/PanVK-Mali-r11.zip
- libvulkan_panfrost.so from JimVulkan/mali-panvk v1.7.0 `mali-panvk-glibc-27.0.0-devel-r11.zip` (sha256 43870eb5…ff40), MIT
- Debian 12 arm64: libwayland-client.so.0 (1.21.0), libxcb-xfixes.so.0 (1.15), libxshmfence.so.1 (1.3), libffi.so.8 (3.4.4) — missing from the rootfs
- ICD json is generated at install time with the real rootfs path; PanVK runs with MESA_VK_WSI_DEBUG=sw
