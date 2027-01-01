# SSD baseline for a Flower host

Use this before adding a host to the lab, after replacing a drive, or when investigating a slowdown. Allow about five minutes per prepared host. Stop other workloads before testing.

Five minutes covers a single quiet pass. For the full qualification, follow the sequence below. Allow 15–30 minutes per prepared drive plus any filesystem initialization. Independent hosts can run in parallel. Keep database workloads stopped throughout.

## Full qualification sequence

1. Identify the SSD, record the host separately and take a SMART snapshot. Use a private drive ID that survives a host swap. In the NVMe reports this is the first eight hex digits of the SHA-256 digest of the Linux controller serial attribute including its trailing newline. Confirm the full digest privately if two IDs collide.
2. Check the root filesystem and its expansion. Record the scheduled trim timer, mount options and initial power setting. On the dedicated test images run a preparatory `sudo fstrim -v /` and record its output separately. This clears the large backlog of unused space on a fresh image. TRIM discards free space and can make deleted files unrecoverable. Use a test filesystem whose free space can be discarded.
3. Wait for both `ext4lazyinit` and `fstrim` to finish. Run the two-minute idle sample and both file workloads in section 2 twice, each pass with its own idle sample. Annotate competing activity and repeat affected passes. Save the original samples too.
4. At the original power setting, repeat the 512-write 4 KiB batch 64 times without sleeps on one initialized 4 MiB temporary file. This totals 32,768 writes or 128 MiB. Record mean and worst batch mean, means of the first and last 16 batches, and temperature. This short test measures repeated writes to a small working set. It cannot measure whole-drive sustained bandwidth.
5. On supported NVMe drives run the temporary APST comparison in section 4. Check the power setting before, between and after the two file workloads. Use one pass disabled, then one after the automatic restoration. Repeat any pass affected by an unrelated discard. Record both settings in microseconds. Never change the power setting during a measured pass.
6. After restoration, take a fresh SMART snapshot, run three controlled TRIM passes as described below and take the final snapshot. Keep the snapshots with the raw timings. Compare the health and error counters at each boundary. Record incomplete or unavailable tests explicitly.
7. Report results by SSD and firmware. Keep CPU, host, device connection and image in the setup notes. Keep ordinary scheduled trim events separate from controlled passes. Exclude USB bridge measurements from an internal-drive ranking.

### Controlled TRIM during synchronous writes

Use only a disposable test filesystem. The following describes the lab's root filesystem test. If testing a different filesystem, verify its mount point and place both temporary files there. Direct all logs to memory or a separate device. The measured workload runs as a regular user. Use administrator rights for SMART, TRIM and controller settings.

- Create one 4 MiB probe file initialized with random data and flush it. Reuse this file for all three passes. Allocate a second temporary file for preparing free space.
- Before each pass, write 1 GiB of random data to the second file in 1 MiB blocks with a final fdatasync. Truncate it to zero, sync the filesystem and wait five seconds. This creates newly freed space on every pass. The actual amount discarded can differ. Record the filesystem-reported bytes and whole-device discard deltas.
- Run continuous batches using the 4 KiB direct synchronous overwrite command in section 2, 512 writes per batch with no sleep between batches. Record absolute timestamps and the device's stat line before and after every batch. Use the elapsed copy time reported by dd for latency.
- After 64 batches, launch `sudo fstrim -v /` asynchronously immediately before batch 65. Record launch and completion timestamps on the same clock as the batches, exit status and output. Continue writing until completion and then run another 64 batches. Stop on a failed trim or write, preserve the evidence and exclude the incomplete pass. Remove only the two temporary files after testing.
- Classify a batch as overlapping if its start precedes trim completion and its end follows trim launch. Verify actual device activity using fields 12 and 14 of the whole-device stat line (completed discards and sectors discarded). Multiply the sector delta by 512 for bytes. Flag any overlap with no observed discards as unverified. A batch duration cannot establish the longest individual write.
- Report mean and maximum batch time before, during and after TRIM, overlap count, first complete batch after TRIM and the actual discarded volume. Keep scheduled trims of hundreds of GiB separate from these roughly 1 GiB trials. If a scheduled trim overlaps another workload, retain the result as an observation and repeat that workload in a quiet window.

### Reading the results

The quiet and APST tables use milliseconds **per write**. The TRIM tables use milliseconds **per 512-write batch**. In the APST table display original → disabled even though the disabled pass runs first. A fast completion time alone cannot verify power-loss durability. An existing controller error count alone cannot establish that the current run caused an error.

Answer two questions independently.

| Question | Evidence |
|---|---|
| Does the device report damage or wear? | SMART health log, kernel errors and changes in error counters |
| What does a durable write cost? | Small writes, spaced large writes and closely spaced large writes |

A drive can be slow after idle and still have a clean health log. A fast benchmark cannot clear a media warning. Use **unverified** wherever a measurement is unavailable. The [first four-host results](ssd-baseline-2026-12-31.md) illustrate the distinction.

## 1. Identify the physical host and disk

Record UTC, hostname, CPU, RAM, drive model, firmware, filesystem, free space, PCIe link, kernel, power settings, cooling and time since imaging. Hostnames can move with cloned disks. Use a private asset ID to distinguish drives of the same model. Keep serial numbers out of public reports.

Run on the test host. The examples assume bash, Linux and ext4. Confirm the test directory resides on the intended device. For a spare data drive use an existing writable directory on its mounted filesystem in place of `$HOME` in both file tests. Check the mount before writing. If it is absent, stop. Never point dd at a block device.

### Comparing a collection of drives

Use the same test machine and boot disk where possible. Keep the candidate drive as a separate mounted data disk. A drive running the OS has a different background workload. Use the same filesystem, idle period, free-space range and cooling for matched comparisons. Run a reference drive again at the end of the series to check for drift. Record any port, cable, adapter or OS change.

| Connection | Example health command | Whole-device counters |
|---|---|---|
| Native NVMe, including M.2 NVMe | `sudo smartctl -q noserial -x /dev/nvme0` | `/sys/block/nvme0n1/stat` |
| Native SATA, M.2 or 2.5-inch | `sudo smartctl -q noserial -x /dev/sda` | `/sys/block/sda/stat` |
| USB adapter | `sudo smartctl --scan-open` then use the detected device and type | Use the actual whole disk shown by lsblk |

Device names above are examples. Verify the parent disk with `lsblk -o NAME,PKNAME,MODEL,REV,SIZE,TRAN,FSTYPE,MOUNTPOINTS`. Use the correct disk in the idle sampler and its partition in the ext4 check. Skip NVMe sysfs commands on SATA. On ATA drives review reported health, error and self-test logs, spare or wear indicators, reallocated, pending and uncorrectable sectors, and interface CRC errors when available. Record the raw data. Attribute definitions and wear scales can differ by vendor. Keep USB results separate because bridge firmware, negotiated speed and SMART passthrough vary. If the bridge hides health data, record it as unavailable. Use the same file workload for all drives.

```bash
date -u
hostname
uptime
uname -sr
lscpu | grep 'Model name'
free -h
lsblk -o NAME,MODEL,REV,SIZE,TRAN,FSTYPE,MOUNTPOINTS
findmnt -T "$HOME"
df -h "$HOME"
podman info --format '{{.Store.GraphRoot}}'
findmnt -T "$(podman info --format '{{.Store.GraphRoot}}')"
cat /sys/class/nvme/nvme0/device/current_link_{speed,width}
cat /sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us
grep . /sys/class/hwmon/hwmon*/{name,temp1_input}
cat /sys/fs/ext4/nvme0n1p2/errors_count
```

### 1a. Save SMART readings before and after each pass

Run this from the host's **administrator account** before the idle sample and again immediately after the warm writes. On these hosts only root can open `/dev/nvme0`. The lab copy of smartctl 7.4 came from Debian 13.8 DVD 1, package `smartmontools_7.4-3_amd64.deb`. The digest below is for that exact executable. Verify the copy in a root-only directory before executing it because the original belongs to the test account.

The following command reads the controller log without starting a self-test. It suppresses the serial number, records the clock, CPU and exit status, and saves a separate private file for each invocation. Use the same command on each lab host. Check the device path first if a host has more than one controller.

```bash
sudo sh -c '
set -eu
f=$(mktemp /root/smartctl.XXXXXXXX)
trap "rm -f $f" EXIT
cp /home/podrunner/flower-ci/smartctl-74 "$f"
echo "b2917fafbc3d87c16ae9cc51850a58c818879197cb79509e404819632c3a32ee  $f" | sha256sum -c - >&2
chmod 700 "$f"
hostname
date -u
grep -m1 "model name" /proc/cpuinfo
rc=0
"$f" -q noserial -x /dev/nvme0 2>&1 || rc=$?
echo "smartctl_exit=$rc"
' | sudo -u podrunner sh -c '
out=$(mktemp "/home/podrunner/flower-ci/smart-$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX.txt") || exit 1
tee "$out"
echo "$out"
'
```

Confirm the checksum says OK and the file includes the expected model, firmware, Critical Warning, Percentage Used, and Media and Data Integrity Errors. A saved filename alone does not confirm a successful read. Keep the complete file private. Review any nonzero smartctl exit status using the [smartctl exit codes](https://manpages.debian.org/trixie/smartmontools/smartctl.8.en.html#EXIT_STATUS). Mark unreadable or missing fields **unverified**.

Collect both files from `/home/podrunner/flower-ci/smart-*.txt`. Record which physical drive and pass they belong to. After a swap match by drive, since hostnames follow the installed OS. A later snapshot cannot reconstruct the pre-test values.

| Record | Compare |
|---|---|
| Critical warning, health assessment, available spare and threshold, percentage used | Check the current state and any changes |
| Media and data integrity errors, error log entries, unsafe shutdowns, power-on hours, data units written | Record before, after and delta. Inspect new error entries individually |
| Temperature, time above warning or critical temperature, thermal transitions | Check changes alongside the workload temperature samples |

Investigate new I/O errors, controller resets, read-only mode or a critical warning before stressing the device. On hosts with system packages installed the following commands provide an alternative manual reading and a kernel log check.

```bash
sudo smartctl -q noserial -x /dev/nvme0
# Alternatively
sudo nvme smart-log /dev/nvme0
sudo journalctl -k -b --no-pager | grep -Ei 'nvme|I/O error|EXT4-fs error|PCIe Bus Error'
```

### 1b. Check for filesystem activity

Record initialization time separately from benchmark latency. Enter a duration only when the kernel's ext4 resize completion and the end of inode-table initialization for that filesystem are both directly timestamped on a common clock. Otherwise leave the cell blank. Polling for `ext4lazyinit` tells us when it is safe to proceed but cannot supply the completion timestamp. Capture filesystem size, inode geometry, competing work and the NVMe power setting. Do not infer completion time from the duration of resize2fs.

After expanding ext4, check for background inode-table initialization. The resize can succeed while this work continues. On ext4 with group checksums, inspect the group flags and geometry. If the command fails or the flags are unavailable, leave this check unverified.

```bash
sudo env LC_ALL=C dumpe2fs /dev/nvme0n1p2 | grep -E '^(Inodes per group|Inode size|Block size|Blocks per group|Group [0-9]+:)'
```

Look for groups without ITABLE_ZEROED. Compare their count over time with idle disk writes. The product of inodes per group and inode size gives the full table size per group. A matching write size alone cannot identify the writer. No reformatting is needed.

## 2. Measure idle activity and synchronous writes

Record two minutes of idle device counters. Record SSD temperature before and after each file test. Use a quiet host and save samples away from the disk under test, for example over SSH. Log any database, scheduled trim, backup, or initialization activity. Repeat the idle check if it shows a recurring writer.

```bash
for sample in {1..121}
do
    date +%s.%N
    cat /sys/block/nvme0n1/stat
    sleep 1
done
```

For this sysfs file, fields 5, 7 and 8 are completed writes, sectors written and cumulative write milliseconds. Fields 16 and 17 are completed flushes and cumulative flush milliseconds. Use differences between samples. Divide elapsed request milliseconds by completed operations, leaving zero-operation intervals blank. Concurrent request times overlap. These means cannot establish an individual stall or application latency.

Run the following in a fresh shell on the test filesystem. It writes only a temporary 4 MiB file. Use the same dd version, block sizes and pauses across hosts. Keep stderr with stdout for dd timings. Discard an incomplete run. Never substitute a device path for the temporary file.

```bash
(
    set -eu
    export LC_ALL=C
    f=$(mktemp "$HOME/storage-probe.XXXXXXXX")
    trap 'rm -f -- "$f"' EXIT
    dd if=/dev/urandom of="$f" bs=1M count=4 conv=fdatasync status=none
    for n in {1..20}
    do
        dd if=/dev/zero of="$f" bs=4096 count=512 oflag=direct,dsync conv=notrunc
        sleep 1
    done
    for n in {1..10}
    do
        dd if=/dev/zero of="$f" bs=2M count=1 oflag=direct,dsync conv=notrunc
        sleep 4
    done
)
```

For the warm comparison, use a new temporary file. Keep the first large write after the pause separate. Report the mean and median of the other 19. The first of the original ten spaced writes follows a one-second pause. The other nine follow four seconds each.

```bash
(
    set -eu
    export LC_ALL=C
    f=$(mktemp "$HOME/storage-probe.XXXXXXXX")
    trap 'rm -f -- "$f"' EXIT
    dd if=/dev/urandom of="$f" bs=1M count=4 conv=fdatasync status=none
    for n in 1 2
    do
        dd if=/dev/zero of="$f" bs=4096 count=512 oflag=direct,dsync conv=notrunc
        sleep 1
    done
    sleep 5
    for n in {1..20}
    do
        dd if=/dev/zero of="$f" bs=2M count=1 oflag=direct,dsync conv=notrunc
        sleep 0.05
    done
)
```

Divide the total dd copy time for the small rounds by 10,240 for mean 4 KiB latency. Each large round measures one 2 MiB application write that the kernel may split. These repeated overwrites measure a narrow workload with zero-filled buffers. They do not measure random IOPS, sustained full-drive bandwidth or individual 4 KiB percentiles.

If idle behavior differs, repeat on the same host, changing one variable at a time. Compare original, temporary test and restored settings. Record readback and verify restoration. A warm-up effect alone does not establish that NVMe power management caused the delay.

## 3. Record the results

Repeat the full idle and file sequence. Record elapsed times in milliseconds and keep the two passes separate. Include a row per host and pass with idle KiB, 4 KiB mean and worst batch mean, spaced 2 MiB mean and median, first large write after the longer pause, warm mean, median and maximum, and sampled temperature. Save raw samples so an unusual mean can be traced to the underlying batches. Compare the drive against its own history first.

Record SMART and kernel findings separately. Label the coverage if only a post-test snapshot is available. Lifetime errors may predate the current test. Repeat after comparable idle time before attributing a difference to hardware.

References include [Linux disk counters](https://docs.kernel.org/admin-guide/iostats.html), [ext4 background initialization](https://www.kernel.org/doc/html/latest/admin-guide/ext4.html) and [smartctl](https://manpages.debian.org/trixie/smartmontools/smartctl.8.en.html).

## 4. Investigate a delay after idle on NVMe

The Intel SSDPEKKF256G8L with firmware L08P showed a repeatable delay on both an i5 and an AMD A12. We changed only the NVMe controller's maximum tolerated power-state latency on the AMD host. Setting it to zero disables autonomous power state transitions (APST) in the [Linux 6.12 NVMe driver](https://github.com/torvalds/linux/blob/v6.12/drivers/nvme/host/core.c). The kernel module default remains unchanged. This setting does not apply to SATA.

### Intel results

The timer restored the original value after three minutes. The test read back the controller setting before, between and after the two file tests in each arm. Values are mean elapsed milliseconds. The 4 KiB figure covers 10,240 writes, the spaced figure covers 10 writes, and the warm figure covers 19 writes.

| Intel on AMD | 4 KiB sync | 2 MiB spaced | 2 MiB warm |
|---|---:|---:|---:|
| Before intervention, two passes | 0.701 | 65.50 | 8.74 |
| APST disabled, 0 µs | 0.490 | 8.84 | 8.85 |
| Original setting restored, 100,000 µs | 0.688 | 68.25 | 9.11 |

Disabling APST reduced mean spaced-write latency by 87% against the restored setting. All ten spaced writes took 8.41–9.28 ms with APST off and 67.72–68.90 ms after restoration. This is evidence for an idle power-state delay on this drive. It does not establish the cause of the earlier 322 ms device-counter observation or measure media health. Disabling low-power states can raise idle power consumption and temperature. Power draw was not measured.

### Intel compared with the reference drives

Each drive ran in a separate AMD A12 host. WD and Micron are pooled means from the two crossover passes at the original setting. Intel has one run per setting. Lower is faster.

| Mean latency | WD SN720 | Micron 256 GB | Intel original | Intel APST off |
|---|---:|---:|---:|---:|
| 4 KiB synchronous | 0.406 ms | 0.527 ms | 0.688 ms | 0.490 ms |
| 2 MiB spaced | 5.48 ms | 10.18 ms | 68.25 ms | 8.84 ms |
| 2 MiB warm | 5.28 ms | 6.80 ms | 9.11 ms | 8.85 ms |

### Matched APST comparisons

Mean milliseconds per write, lower is faster. On each host we ran one pass with APST off first, then one after the timer restored 100,000 µs (on). Each pass used the sample counts above. Compare settings within a row. The reference table above uses earlier passes for WD and Micron.

| Host and drive | 4 KiB sync on | Off | 2 MiB spaced on | Off | 2 MiB warm on | Off |
|---|---:|---:|---:|---:|---:|---:|
| big50 Micron MTFDHBA256TCK | 0.523 | 0.523 | 10.23 | 6.89 | 8.80 | 6.80 |
| big51 Samsung MZVLB512HAJQ | 2.213 | 2.193 | 13.25 | 7.04 | 7.73 | 6.95 |
| big52 WD SN720 | 0.412 | 0.406 | 5.66 | 5.35 | 5.32 | 5.21 |
| big53 Intel SSDPEKKF256G8L | 0.688 | 0.490 | 68.25 | 8.84 | 9.11 | 8.85 |

The Micron's spaced writes improved by 33% with APST off. Its warm median changed only from 6.96 to 6.73 ms. A 25.36 ms sample contributed to the higher warm mean with APST on.

The Intel showed the clearest benefit. The Samsung's spaced writes improved by 47%, while its small synchronous writes still took about 2.2 ms. On the WD the largest change was 0.31 ms for spaced writes. With only one pass per setting, I would keep the WD default.

### Temporary comparison

Check the model and original value first. For this lab's single-controller hosts use the controller-specific path below. The example assumes the original value is 100000. Change neither the global kernel default nor the generic server image. While the timer is active run only the two file workloads in section 2. Do the two-minute idle check separately so the timer cannot expire during a trial. Check the value again at each boundary. Discard any arm that spans a change.

```bash
cat /sys/class/nvme/nvme0/model
cat /sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us
sudo sh -ec 'p=/sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us; grep -q "INTEL SSDPEKKF256G8L" /sys/class/nvme/nvme0/model; test "$(cat "$p")" = 100000; systemd-run --on-active=180s --timer-property=AccuracySec=1s /bin/sh -c "echo 100000 > $p"; echo 0 > "$p"; cat "$p"'
```

After the automatic rollback confirm the original value and repeat the same workloads. For another model, verify its original setting and adjust the model guard and rollback value before the test. Judge the result by the workload that was slow.

### Optional persistent setting for the tested Intel model

The following is a host-specific systemd unit for a machine where the tested drive is nvme0. The condition checks the model. If the controller moves to another index the unit will skip it. Save as `/etc/systemd/system/intel-nvme-apst.service` using sudoedit. Check the controller and firmware before enabling. The temporary trial above did not install this unit.

```ini
[Unit]
Description=Disable NVMe APST on the Intel SSDPEKKF256G8L
ConditionPathExists=/sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us

[Service]
Type=oneshot
ExecCondition=/usr/bin/grep -Eq "^INTEL[[:space:]]+SSDPEKKF256G8L[[:space:]]*$" /sys/class/nvme/nvme0/model
ExecStart=/bin/sh -c "echo 0 > /sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us"
RemainAfterExit=yes

[Install]
WantedBy=multi-user.target
```

Enable it once. Check the readback immediately and again after the next boot. Expect 0 on the matching controller. A skipped service will leave the value unchanged.

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now intel-nvme-apst.service
systemctl status intel-nvme-apst.service --no-pager
cat /sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us
```

To undo the change on the tested Intel drive, disable the service and explicitly restore the original value. Stopping the service alone leaves the current setting in effect.

```bash
sudo systemctl disable --now intel-nvme-apst.service
sudo sh -ec 'grep -q "INTEL SSDPEKKF256G8L" /sys/class/nvme/nvme0/model; echo 100000 > /sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us'
cat /sys/class/nvme/nvme0/power/pm_qos_latency_tolerance_us
```
