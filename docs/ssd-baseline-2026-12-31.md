# Four-host SSD baseline

31 December 2026 · [Test procedure](ssd-baseline.md)

**Use big52 as the reference host for these file tests.** It had the lowest mean latency in each condition on both passes. Keep big53 in service for now and investigate its delay after idle. Big51 had the slowest small synchronous writes. The results describe these four systems, with one drive per model.

## Two passes, databases stopped

All values below are milliseconds, with pass 1 and pass 2 shown side by side. Smaller is faster. Each cell reports the arithmetic mean for the condition.

| Host | Drive | 4 KiB synchronous | 2 MiB spaced | 2 MiB warm |
|---|---|---:|---:|---:|
| big50 | Micron | 0.533 / 0.534 | 10.47 / 9.88 | 9.39 / 9.38 |
| big51 | Samsung | 2.165 / 2.167 | 15.43 / 15.76 | 9.25 / 8.82 |
| big52 | WD | 0.387 / 0.381 | 5.54 / 5.49 | 5.23 / 5.28 |
| big53 | Intel | 0.634 / 0.768 | 66.49 / 63.66 | 7.30 / 7.61 |

Each host completed both passes. Per pass, 20 batches of 512 small writes give 10,240 writes. The small-write measurement divides the total dd elapsed time by the count. Only batch means are available. Ten 2 MiB writes followed, with a one-second gap before the first and about four seconds before each subsequent write. A second file received two small-write batches and then a longer pause. We measured its first large write separately and averaged the following 19 with 50 ms sleeps. All requests used direct synchronous writes to a temporary file on ext4. Podman workloads were stopped. The second pass also checked for database processes at both ends.

### What the means hide

| Host | First 2 MiB after longer pause | Median spaced 2 MiB | Median warm 2 MiB | Worst warm 2 MiB |
|---|---:|---:|---:|---:|
| big50 | 10.09 / 10.44 | 10.59 / 10.40 | 7.16 / 7.00 | 30.30 / 29.53 |
| big51 | 15.25 / 15.52 | 15.29 / 15.59 | 8.68 / 8.50 | 12.62 / 12.68 |
| big52 | 5.50 / 5.51 | 5.51 / 5.47 | 5.22 / 5.26 | 5.56 / 5.85 |
| big53 | 66.28 / 66.42 | 66.44 / 65.90 | 7.31 / 7.20 | 7.61 / 12.30 |

- **Big53** took about nine times as long for a typical spaced write as for a warm one. Both first writes after the longer pause took about 66 ms. The median small-write batch was stable at 0.642 / 0.643 ms per write. The first two batches of pass 2 averaged 1.82 and 1.90 ms per write, raising the overall mean. Power-state exit latency is plausible. No power setting was changed, so this test cannot assign a cause.
- **Big50** had warm outliers near 30 ms on both passes even though the median was near 7 ms.
- **Big51** averaged about 5.6 times big52's small-write latency on both passes. A performance limitation alone does not establish media damage.
- **Big52** had the tightest warm range. All 38 warm samples were below 6 ms.

## Inventory and background activity

| Host | CPU | NVMe model | Firmware | Written during two idle minutes, KiB | Highest sampled SSD temperature per file-test pass, °C |
|---|---|---|---|---:|---:|
| big50 | AMD PRO A12-8870E | MTFDHBA256TCK-1AS1AABHA | HPS0V23 | 16 / 400 | 30.85 / 41.85 |
| big51 | AMD PRO A12-8870E | MZVLB512HAJQ-000L7 | 5L2QEXA7 | 0 / 208 | 22.85 / 42.85 |
| big52 | AMD PRO A12-8870E | WDC PC SN720 SDAQNTW-512G-1001 | 10190101 | 0 / 224 | 31.85 / 35.85 |
| big53 | Intel Core i5-6500 | INTEL SSDPEKKF256G8L | L08P | 16 / 216 | 23.85 / 29.85 |

All four reported Linux 6.12.117+deb13-amd64, PCIe 8 GT/s ×4 and a controller latency tolerance of 100,000 µs. The second pass followed a different workload and started warmer on several hosts. The temperature snapshots include the start of idle monitoring for pass 2. They are not continuous thermal traces. The ext4 error counter and all three PCIe AER error totals were zero on every host at the start and end of pass 2.

Yesterday's big53 figure of 322 ms came from the ratio of cumulative device write milliseconds to completed write requests over 12 minutes. Requests can overlap. In 148 sampling intervals, the device wrote about 2 MiB each time. Neither idle pass today contained that pattern. The old timing fits background ext4 initialization after expansion, but no process trace identified the writer. The 66 ms delay recorded here measures one timed application write under different conditions. The old and new observations may have separate causes.

## SMART health

**Unverified on all four SSDs.** Neither pass has paired controller snapshots. The follow-up on 31 December at 22:58 UTC returned permission denied on big50 and big52 (smartctl exit 2). Big51 and big53 were unreachable over SSH before the planned swap. These are collection gaps. Filesystem and PCIe counters do not establish wear, spare capacity or media integrity.

Use the [administrator capture step](ssd-baseline.md#1a-save-smart-readings-before-and-after-each-pass) for the next comparison. Label any readings acquired after these tests as follow-up snapshots.

## Follow-up after the drive swap

The Intel's spaced-write delay followed it to the AMD box. Switching off autonomous power state transitions brought the mean to 8.84 ms. Restoring the original setting brought it back to 68.25 ms. See the [APST comparison and optional Intel configuration](ssd-baseline.md#4-investigate-a-delay-after-idle-on-nvme). The Samsung's small-write mean stayed around 2.2 ms on the i5 after reimaging.
