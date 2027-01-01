# Debian 13 images for the lab

Build two reusable Clonezilla images, one headless server and one desktop. Both should boot on the Intel and AMD machines, expand to a larger disk offline and acquire a unique identity. These instructions assume amd64, UEFI, GPT and a single plain ext4 root partition. Encrypted disks, LVM, RAID and separate home partitions need a different growth procedure.

**Validation status.** The generic server image on the Intel NVMe booted on an i5 and then an AMD A12. Its onboard NIC changed from eno1 to enp1s0 and the static address remained reachable. The next revision below still needs a fresh restore test. Prefer it for planned rebuilds. Keep a known-good image and back up unique data before replacing an installation.

## 1. Build small templates

Use a clean installation. Keep the existing working disk disconnected. Boot the Debian installer in UEFI mode and select manual partitioning. Suggested starting sizes follow.

| Partition | Server | Desktop |
|---|---:|---:|
| EFI system partition, FAT32, mounted at `/boot/efi` | 1 GiB | 1 GiB |
| Root, ext4, mounted at `/` | 24 GiB | 48 GiB |
| Remaining space | Unallocated | Unallocated |

Adjust root size for the software you need. Keep root last. Use a swap file if needed. A swap partition at the end blocks growth. You can also install with a full-size root and shrink it offline in step 4. For a routine whole-disk restore in Beginner mode, use a **source disk** no larger than the smallest target's actual byte count. Two nominally 256 GB disks can have different capacities.

- **Server** — select SSH server and standard system utilities. Create a local administrator with tested sudo access and a separate unprivileged account for rootless Podman. Install Podman, verify subordinate UID and GID mappings, and run `podman info` as the runner. Keep database volumes, passwords and running containers out of the template.
- **Desktop** — select the desktop environment and use NetworkManager. Leave wired interfaces out of ifupdown. Remove personal accounts, saved Wi-Fi credentials, browser profiles and private keys from the template.
- **Both** — select the generic driver option. Include the firmware packages required by the target hardware. If the installer offers the extra removable-media EFI boot path, install it for this dedicated single-OS template. Firmware boot entries stored on the laptop do not travel with the disk. Check for `/boot/efi/EFI/BOOT/BOOTX64.EFI` before relying on unattended first boot.

Check the layout and boot mode before continuing.

```bash
test -d /sys/firmware/efi && echo UEFI
lsblk -b -o NAME,SIZE,MODEL,SERIAL,FSTYPE,MOUNTPOINTS
findmnt /
sudo ls -R /boot/efi/EFI
```

### Server image revision 2

Build on the offline template with the administrator account. The lab's Debian 13.8 amd64 media lists smartmontools and [util-linux-extra](https://packages.debian.org/trixie/amd64/util-linux-extra/filelist) on DVD 1 and chrony on DVD 2. Register each disc with `sudo apt-cdrom add` if needed. Review the package changes. Debian may replace systemd-timesyncd when installing chrony.

```bash
sudo apt install smartmontools chrony util-linux-extra
/usr/sbin/smartctl --version
/usr/sbin/chronyd -v
/usr/sbin/hwclock --version
```

Run the [automatic Chrony setup](sync-time.txt) once on the server template before capture. The service starts at boot, uses only 192.168.1.20 and retries if the workstation is offline. With [rtcsync](https://manpages.debian.org/trixie/chrony/chrony.conf.5.en.html), Linux periodically copies synchronized system time to the hardware clock. The lab workstation can serve its own clock offline. Check its time before relying on it.

Keep [configure-host.txt](configure-host.txt) and [sync-time.txt](sync-time.txt) beside the existing `extend-root.txt`. On the template, run the following from the repository root if the notes live in `/`. Adjust the source and destination for removable media or another directory.

```bash
sudo install -m 0644 docs/configure-host.txt docs/sync-time.txt /
```

For the lab's default-drop firewall, add these rules to the existing chains in `/etc/nf-iptables.sh` before capture. Keep the SSH rules. Leave host-specific peer addresses out of the template. Verify the active rules after reboot with `sudo nft list ruleset`.

```nft
# Inside input
ip saddr 192.168.1.20 udp sport 123 ct state established accept
# Inside output
ip daddr 192.168.1.20 udp dport 123 ct state { new, established } accept
```

After each restore, use the console to set NAME and IP in the commands from `configure-host.txt`. The commands assume the static lab profile below, a /24 network and a single local hostname entry with an optional .f alias. Check the printed files before rebooting. On the workstation, keep one permanent `allow` line per client in `/etc/chrony/conf.d/flower-cluster.conf`. Preserve the existing bind address and local stratum. After adding an address, verify with `sudo /usr/sbin/chronyd -p` and run `sudo systemctl restart chrony.service` once. Check that the workstation firewall allows UDP 123 for that client. No recurring setup is needed.

On the next restored server, check the name and IP from the console, verify the booted NIC and synchronize before starting a workload. Confirm the hardware clock survives a cold boot. Collect [SSD health](ssd-baseline.md) with the installed smartctl. The older portable copy is only needed for hosts without the package.

## 2. Make early boot portable

Check the effective driver policy. The installer can put `MODULES=dep` in `conf.d/driver-policy`, overriding the main file. [Debian documents the override order](https://manpages.debian.org/trixie/initramfs-tools-core/initramfs.conf.5.en.html).

```bash
grep -nH '^MODULES=' /etc/initramfs-tools/initramfs.conf /etc/initramfs-tools/conf.d/*
cat /etc/initramfs-tools/modules
cat /proc/swaps
grep -RH '^RESUME=' /etc/initramfs-tools/conf.d/
```

If needed, use `sudoedit /etc/initramfs-tools/conf.d/driver-policy` and set `MODULES=most`. Check for later overrides. On a template without hibernation, replace stale resume UUIDs with `RESUME=none` in `/etc/initramfs-tools/conf.d/resume`. Check that every UUID in `/etc/fstab` belongs to the template.

Build and inspect the initramfs before the last shutdown.

```bash
sudo update-initramfs -u -k all
ls -lh /boot/initrd.img-*
sudo lsinitramfs /boot/initrd.img-$(uname -r) | grep -E '/(nvme[-_]core|nvme|ahci|sd_mod|xhci[-_]pci|ehci[-_]pci|usbhid|hid[-_]generic)\.ko'
```

Check the kernel that will actually boot if it differs from the running kernel. A built-in driver will appear as `=y` in the kernel config. If required loadable drivers are absent, add the missing module names, one per line, with `sudoedit /etc/initramfs-tools/modules`, then rebuild and inspect again. The lab's SATA-to-NVMe move needed particular attention to `nvme`, `nvme_core`, `usbhid`, `hid_generic`, `xhci_pci` and `ehci_pci`. Missing storage support can produce a root UUID alert with an unresponsive keyboard.

## 3. Select one wired port on the server

For Debian ifupdown, use this in `/etc/network/interfaces` on the template. Remove conflicting physical NIC definitions from included files. Use DHCP only if the staging LAN provides it.

```text
source /etc/network/interfaces.d/*

auto lo
iface lo inet loopback

auto /en[op]*/1=lan
iface lan inet dhcp
```

For static staging, replace the last line with the following example. Reserve an unused IP first and substitute your own gateway. Configure a working DNS resolver if names are needed.

```text
iface lan inet static
    address 192.168.1.99/24
    gateway 192.168.1.1
```

[Debian's pattern syntax](https://manpages.debian.org/trixie/ifupdown/interfaces.5.en.html#PATTERN_MATCHING_INTERFACES) maps the first known matching interface to the logical profile `lan`. It does not check for a live cable.

| Pattern | Intended use |
|---|---|
| `/en[op]*/1=lan` | Onboard names such as `eno1`, `enp1s0` and `enp0s31f6`. Skips USB names starting with `enx`. |
| `/enx*/1=lan` | First matching USB adapter present at boot. |
| `/en*/1=lan` | First matching Ethernet interface, including USB. |

For a known faulty onboard NIC, explicitly configure the working adapter on that host. For a late USB adapter, use `allow-hotplug` and an explicit physical name with a matching iface stanza. Dry-run before disconnecting the console.

```bash
ip -br link
sudo ifup --no-act --force -a
```

Check the chosen device in the printed commands. Test an actual reboot on the staging LAN before sealing the template. Plan to connect only one clone at a time with the staging IP.

## 4. Enable growth as the last build step

Finish all test boots first. On the source template, install [cloud-initramfs-growroot](https://packages.debian.org/trixie/cloud-initramfs-growroot) to extend the root partition during early boot. [systemd-growfs](https://manpages.debian.org/trixie/systemd/systemd-growfs.8.en.html) extends the filesystem to the new partition boundary. Both run locally. Arrange package media or a working mirror during the build.

```bash
sudo apt install cloud-initramfs-growroot
sudoedit /etc/fstab
```

Add `x-systemd.growfs` to the existing root mount options. Preserve the real UUID, other options and final fields. For example,

```text
UUID=<existing-root-uuid> / ext4 errors=remount-ro,x-systemd.growfs 0 1
```

Verify the result.

```bash
sudo findmnt --verify --verbose
sudo update-initramfs -u -k all
sudo lsinitramfs /boot/initrd.img-$(uname -r) | grep -E 'growroot|growpart'
sudo apt clean
```

**Power off and boot directly into Clonezilla Live.** Booting the installed OS again may consume the free space on the source. Do not use this procedure if the free space must stay available for another OS or data partition.

### Optional offline shrink after a full-size install

Skip this step if the layout already fits. Shrinking controls how small a disk the partitions can fit on. Compression and the amount of used data largely determine the archive size.

1. Back up anything you need. Either boot [GParted Live](https://gparted.org/livecd.php) or power down the template machine and attach its disk to a second Linux workstation over USB. On Debian, install the editor with `sudo apt install gparted`. Check `lsblk -o NAME,MODEL,SERIAL,SIZE,LOG-SEC,TRAN,FSTYPE,MOUNTPOINTS`. Verify the enclosure presents the same logical sector size as the original connection. Unmount any automounted template partitions and launch `sudo gparted`. Identify the template by serial and capacity, keeping clear of the workstation's system disk. Confirm template root is plain ext4, unmounted and last. Stop if another partition follows it.
2. Select root and choose **Resize/Move**. Leave **Free space preceding** unchanged. Reduce **New size** from the right edge, leaving ample room above used space. For example, 24 GiB is 24576 MiB and 48 GiB is 49152 MiB. Leave the EFI partition untouched.
3. Review the pending operation. It should shrink the filesystem and its partition without moving the start. Apply it and check for errors. Never shorten the partition under a larger filesystem. See the [GParted manual](https://gparted.org/display-doc.php?name=help-manual).
4. Record the new layout with `sudo parted -l`. Go directly to Clonezilla Live. A normal boot with growroot enabled can undo the shrink.

## 5. Seal and capture

Work from live media with the installed OS shut down. Identify the template root by model, serial, partition size and UUID. In the example below, replace the placeholder with its actual UUID. If the mount or identity check fails, stop. Never apply these steps to the running workstation.

```bash
lsblk -o NAME,MODEL,SERIAL,SIZE,FSTYPE,UUID,MOUNTPOINTS
sudo mkdir -p /mnt/template
sudo mount /dev/disk/by-uuid/REPLACE_WITH_TEMPLATE_ROOT_UUID /mnt/template
findmnt --mountpoint /mnt/template
sudo cat /mnt/template/etc/hostname
sudo ls -l /mnt/template/var/lib/dbus/machine-id
```

Only on the verified, disposable template, clear machine-specific identity. Preserve the D-Bus symlink to `/etc/machine-id`. If the D-Bus path is a regular file, remove that stale copy. Systemd [generates a fresh ID at boot](https://manpages.debian.org/trixie/systemd/machine-id.5.en.html).

```bash
sudo truncate -s 0 /mnt/template/etc/machine-id
if ! sudo test -L /mnt/template/var/lib/dbus/machine-id; then
    sudo rm -f /mnt/template/var/lib/dbus/machine-id
fi
sudo rm -f /mnt/template/var/lib/systemd/random-seed
sudo find /mnt/template/etc/ssh -maxdepth 1 -type f -name 'ssh_host_*_key*' -delete
sync
sudo umount /mnt/template
```

Skip the SSH command if the SSH directory does not exist. Remove any site-specific credentials, DHCP leases and personal authorized keys before capture. Keep template media protected. A reusable password would grant access to every freshly installed host.

1. Choose **device-image**, then **local_dev** for a separate image repository. Verify the repository disk by serial number.
2. Choose **savedisk** and select the template disk as source. Give each profile a distinct name, for example `deb13-server-amd64-v1` and `deb13-desktop-amd64-v1`.
3. Use the filesystem-aware default imaging mode and compression. Enable image verification. Keep the verified image and a record of its source disk size, partition layout and kernel. See the [Clonezilla save guide](https://clonezilla.org/clonezilla-live/doc/01_Save_disk_image/).

## 6. Restore and personalize

**Restoring overwrites the destination disk.** Disconnect unrelated disks. Boot Clonezilla in UEFI mode, select the image repository, choose **restoredisk**, then confirm the destination by serial and actual byte count. Keep the saved partition layout (`-k0` when offered). Leave the trailing space for growroot. Avoid bypassing disk-size checks. See the [Clonezilla restore guide](https://clonezilla.org/clonezilla-live/doc/02_Restore_disk_image/).

**Smaller destination exception.** A 512 GB source still appears as 512 GB after shrinking root. Beginner mode may reject a 256 GB target. [Clonezilla Expert mode](https://clonezilla.org/clonezilla-live/doc/11_lite_server/advanced/09-advanced-param-contents.php) offers `-icds` to skip the size check. It does no shrinking. Only consider it on a disposable target after verifying equal logical sector sizes and that every saved partition ends comfortably within the target's last usable sector, leaving room for GPT metadata. Keep the original layout with `-k0`. Check the restored GPT and partition boundaries before boot. If uncertain, use a smaller source disk.

Before the first network boot, use the live shell to mount the restored root at `/mnt/template` as above. Verify the **destination** serial again. Do not attach two disks carrying the same cloned UUIDs. On a server, generate unique SSH host keys now so SSH can start headless. [ssh-keygen -A](https://manpages.debian.org/trixie/openssh-client/ssh-keygen.1.en.html) creates missing keys only. If old private host keys are present, stop and check the sealed image.

```bash
sudo find /mnt/template/etc/ssh -maxdepth 1 -name 'ssh_host_*_key'
sudo chroot /mnt/template ssh-keygen -A
sudo ssh-keygen -lf /mnt/template/etc/ssh/ssh_host_ed25519_key.pub
```

Record the fingerprint. Set the unique hostname in `/mnt/template/etc/hostname` and its matching entry in `/mnt/template/etc/hosts`. Assign the permanent static address in `/mnt/template/etc/network/interfaces` if appropriate. Set unique credentials from a trusted console before allowing network access. Unmount the restored root and boot from the target disk.

## 7. Prove the restore

```bash
lsblk -o NAME,SIZE,FSTYPE,MOUNTPOINTS
df -h /
findmnt /
ip -br address
ip route
date -u
systemctl --failed
sudo journalctl -b -u systemd-growfs-root.service --no-pager
```

- **Partition stayed small** — inspect `sudo parted -l`, verify root is last and check the booted initramfs for growroot. A GPT backup header left at the source disk boundary needs investigation before manual partition edits.
- **Partition grew but ext4 stayed small** — verify the root mount options and the growfs journal. On a backed-up, plain ext4 root with the larger partition already visible, [resize2fs](https://manpages.debian.org/trixie/e2fsprogs/resize2fs.8.en.html) supports online expansion. Never attempt an online shrink.
- **Server** — confirm SSH fingerprint, sudo access, rootless Podman, clock sync and Ethernet after reboot. Set the hardware clock correctly before performance tests. Never allow a restored stale Galera data directory to bootstrap a cluster.
- **Desktop** — check display, keyboard, audio, networking, suspend and resume. Reboot once more and check that the machine ID and host keys are stable within that clone and unique across clones.

Record results before using the templates for unattended deployment.

| Profile | Target | Auto-growth | Network | Second boot |
|---|---|---|---|---|
| Server | 256 GB | Pending | Pending | Pending |
| Server | 512 GB | Pending | Pending | Pending |
| Desktop | 256 GB | Pending | Pending | Pending |
| Desktop | 512 GB | Pending | Pending | Pending |
