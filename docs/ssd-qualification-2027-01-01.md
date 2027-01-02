# SSD qualification — eight NVMe drives

1 January 2027 UTC. The WD SN720, Micron, Intel and both Samsung drives ran on fresh installations. UMIS combines the earlier APST runs with a subsequent controlled TRIM test on the same drive. HP remains a reference drive and is unavailable for deployment. The drive name and ID follow the SSD across host swaps. The AirDisk SATA had no compatible internal test setup and has no result.

## Drive selection

| Host | Role | Selected SSD | Drive ID |
|---|---|---|---|
| big50 | Benchmark driver | BIWIN NS200 512 GB | `33a1d374` |
| big51 | Galera member | Micron 2200 256 GB | `01b07059` |
| big52 | Galera member | Intel SSDPEKKF256G8L 256 GB | `269d7c89` |
| big53 | Galera member | WD PC SN720 512 GB | `7a82757a` |

BIWIN replaced UMIS on the driver after the [standalone MariaDB and Galera trials](../flower-cluster/docs/02-hp-elitedesk-mariadb-galera.md). Those results describe the UMIS configuration. The BIWIN follow-up below tested storage durability on big50 alone.

## Full SSD comparison

Mean milliseconds per write, original NVMe power setting → APST disabled. Lower is faster. Sort order is the disabled 4 KiB result. Each TRIM number is the longest overlapping **batch of 512 writes** in that pass, in milliseconds at the original power setting. A blank cell means no qualifying measurement.

| Drive | Init time | 4 KiB sync | 2 MiB spaced | 2 MiB warm | TRIM batches, APST on | SMART used |
|---|---|---:|---:|---:|---:|---:|
| BIWIN SSD 512 GB |  | 0.0280 → 0.0245 | 6.73 → 3.54 | 3.52 → 3.55 | 1351.5 / 118.7 / 116.1 | 0% |
| WD SN720 512 GB |  | 0.484 → 0.390 | 5.96 → 5.17 | 5.11 → 5.07 | 197.6 / 201.1 / 216.6 | 7% |
| Intel SSDPEKKF256G8L 256 GB |  | 0.591 → 0.403 | 68.31 → 8.88 | 8.80 → 9.20 | 914.3 / 560.4 / 585.4 | 4% |
| UMIS 256 GB |  | 0.441 → 0.436 | 39.12 → 9.43 | 11.45 → 9.45 | 592.7 / 584.4 / 588.3 | 3% |
| Micron MTFDHBA256TCK 256 GB |  | 0.567 → 0.569 | 9.78 → 6.93 | 6.96 → 6.60 | 500.9 / 338.4 / 338.7 | 31% |
| HP EX900 Plus 2 TB |  | 0.756 → 0.720 | 17.95 → 6.17 | 5.99 → 5.93 | 692.6 / 615.0 / 487.3 | 3% |
| Samsung MZVLW256HEHP 256 GB |  | 1.945 → 1.932 | 13.24 → 7.86 | 8.76 → 8.59 | 1282.2 / 1035.0 / 1065.1 | 2% |
| Samsung MZVLB512HAJQ 512 GB |  | 2.209 → 2.198 | 13.87 → 7.89 | 6.86 → 7.11 | 1465.3 / 1335.3 / 1351.5 | 3% |

The resize log gives only the start of background initialization. The worker was polled and no exact finish timestamp was recorded. The initialization column is therefore blank. SMART used is the NVMe Percentage Used reading.

## Controlled TRIM comparison

Each pass freed a new 1 GiB allocation. The trim volume is the measured device discard delta. Times are milliseconds per 512-write batch. Before and after are 64-batch means. During is the maximum overlapping batch time. Next is the first complete batch after the trim. These timings cannot quantify individual write latency.

| Drive | Pass | MiB discarded | Before | During | Next | After |
|---|---:|---:|---:|---:|---:|---:|
| BIWIN SSD 512 GB | 1 | 1193.7 | 14.5 | 1351.5 | 10.1 | 13.5 |
| BIWIN SSD 512 GB | 2 | 1144.0 | 13.9 | 118.7 | 17.8 | 15.4 |
| BIWIN SSD 512 GB | 3 | 1024.0 | 13.9 | 116.1 | 17.8 | 16.3 |
| WD SN720 512 GB | 1 | 1230.7 | 155.1 | 197.6 | 140.0 | 160.5 |
| WD SN720 512 GB | 2 | 1144.3 | 162.3 | 201.1 | 166.1 | 161.2 |
| WD SN720 512 GB | 3 | 1024.3 | 162.2 | 216.6 | 163.8 | 160.3 |
| Intel SSDPEKKF256G8L 256 GB | 1 | 1204.2 | 172.3 | 914.3 | 169.2 | 172.8 |
| Intel SSDPEKKF256G8L 256 GB | 2 | 1144.3 | 175.8 | 560.4 | 181.6 | 173.8 |
| Intel SSDPEKKF256G8L 256 GB | 3 | 1024.3 | 156.5 | 585.4 | 140.7 | 154.7 |
| UMIS 256 GB | 1 | 1154.0 | 221.4 | 592.7 | 218.3 | 219.5 |
| UMIS 256 GB | 2 | 1144.0 | 221.4 | 584.4 | 228.8 | 219.7 |
| UMIS 256 GB | 3 | 1024.0 | 222.5 | 588.3 | 217.4 | 219.3 |
| Micron MTFDHBA256TCK 256 GB | 1 | 1232.6 | 189.1 | 500.9 | 190.5 | 185.8 |
| Micron MTFDHBA256TCK 256 GB | 2 | 1144.2 | 188.3 | 338.4 | 191.4 | 187.0 |
| Micron MTFDHBA256TCK 256 GB | 3 | 1024.3 | 187.4 | 338.7 | 189.2 | 186.5 |
| HP EX900 Plus 2 TB | 1 | 1260.4 | 267.9 | 692.6 | 204.7 | 208.1 |
| HP EX900 Plus 2 TB | 2 | 1178.2 | 209.7 | 615.0 | 210.0 | 207.0 |
| HP EX900 Plus 2 TB | 3 | 1024.3 | 209.2 | 487.3 | 205.0 | 206.0 |
| Samsung MZVLW256HEHP 256 GB | 1 | 1235.4 | 988.4 | 1282.2 | 983.8 | 986.8 |
| Samsung MZVLW256HEHP 256 GB | 2 | 1144.0 | 987.9 | 1035.0 | 982.7 | 986.4 |
| Samsung MZVLW256HEHP 256 GB | 3 | 1024.0 | 986.9 | 1065.1 | 989.9 | 986.7 |
| Samsung MZVLB512HAJQ 512 GB | 1 | 1194.6 | 1123.9 | 1465.3 | 1125.0 | 1125.5 |
| Samsung MZVLB512HAJQ 512 GB | 2 | 1144.3 | 1125.0 | 1335.3 | 1132.2 | 1124.1 |
| Samsung MZVLB512HAJQ 512 GB | 3 | 1024.0 | 1124.7 | 1351.5 | 1126.4 | 1124.1 |

Two BIWIN batches overlapped each TRIM command. Their means were 680.7, 67.5 and 65.1 ms. Batch 66 was the slowest in each pass and contained all but 4 KiB of the three passes' discards combined. That 4 KiB was discarded between batches 65 and 66 in pass two. Whole-pass device counts matched all three reported discard volumes. Earlier BIWIN and UMIS samples during much larger scheduled discards are excluded.

## Setup and scope

| Drive | Drive ID | Host during test | Platform | Firmware |
|---|---|---|---|---|
| BIWIN NS200 | 33a1d374 | big50 | Intel i5 | 52AAT8KA |
| WD SN720 | 7a82757a | big53 | AMD A12 | 10190101 |
| Intel SSDPEKKF256G8L | 269d7c89 | big52 | AMD A12 | L08P |
| UMIS | 1a2c190c | big50 | Intel i5 | 2.1C0628 |
| Micron 2200 | 01b07059 | big51 | AMD A12 | HPS0V23 |
| HP EX900 Plus | 835d9562 | big51 | AMD A12 | 1.4.7.61 |
| Samsung MZVLW256HEHP | 6b2de30c | big50 | Intel i5 | 5L7QCXB7 |
| Samsung MZVLB512HAJQ | 71b38f14 | big50 | Intel i5 | 5L2QEXA7 |

The four fresh runs used native NVMe, root ext4, no database workload, an initial unmeasured filesystem trim, two quiet passes, a continuous 128 MiB write check, then one APST-off and one restored pass. The two settings were checked three times per pass. The first three timing columns use that matched pair. The earlier UMIS result uses its clean repeat after scheduled trim. These are individual drives and different hosts. Results alone cannot establish power-loss durability or predict database throughput.

## Findings

BIWIN had the fastest quiet writes and the shortest overlapping batches in rounds two and three. Its first overlapping maximum reached 1.35 s. WD had the lowest worst case across three rounds at 216.6 ms.

The original WD, Micron, Intel and Samsung 512 GB passes each recorded discards in batch 65. The 256 GB Samsung did too. Its scheduled TRIM ran separately between passes two and three. No permanent power changes were made.

SMART passed with zero media errors and no new error-log entries on the WD, Micron, Intel and both Samsung drives. Lifetime counts remained at 13 for WD, 7 for Micron, 0 for Intel, 1,546 for Samsung 512 GB and 1,361 for Samsung 256 GB. Earlier HP SMART passed.

BIWIN passed SMART with 0% used, zero media errors and zero error-log entries before and after the baseline. Linux logged a missing or invalid SUBNQN at boot. Write-back caching stayed enabled. APST returned to 100,000 µs. The current BIWIN measurements supersede its earlier timings in this comparison.

UMIS passed SMART before and after all three controlled TRIM passes, with 3% used, zero media errors and zero error-log entries. Temperature rose from 24 to 41 °C. The device discard bytes matched fstrim in batch 65 of each pass. The next batch took 217–229 ms, close to the pre-TRIM means of 221–222 ms.

## BIWIN NS200 power-loss tests

**All 53,441 writes acknowledged to an independent laptop survived two sudden power cuts.** Both runs used firmware `52AAT8KA`, ext4, write-back caching and the original APST latency tolerance of 100,000 µs. The 24.5 µs mean in the comparison came from a separate APST-off timing test.

The writer appended numbered 4 KiB records sequentially within a preallocated file. After each successful `fdatasync()`, it sent the run ID and record number to the laptop. Only big50 lost power. After each reboot, we regenerated every witnessed record, compared it byte for byte and checked the full sequence against the laptop's SHA-256 digest.

| Power cut | Witnessed writes | Missing or corrupt | SMART unsafe shutdowns |
|---|---:|---:|---:|
| 1 · No competing writer | 40,979 | 0 | 25 → 26 |
| 2 · Two concurrent direct writers | 12,462 | 0 | 26 → 27 |

The separate 16,384-record control matched before and after the first cut. SMART still showed zero media errors and zero error-log entries after the second cut.

### Sustained writes during the second cut

Two workers issued 1 MiB direct writes to a separate file. Throughput dropped around 70 GiB and stayed low for over 50 seconds before the cut. The final sample recorded 93,584 MiB written and a composite temperature of 58.85 °C.

| Elapsed time | Median throughput of two-second samples |
|---|---:|
| 14–43 s | 1,637.4 MiB/s |
| 46–100 s | 384.1 MiB/s |

### What the results establish

The board photograph identifies a [Silicon Motion SM2263EN controller](https://www.siliconmotion.com/download/3bo/a/SM2263ENXT_PB_EN.pdf). [BIWIN's NS200 specifications](https://www.biwin.com.cn/product/detail/58) list TLC NAND and external cache support, with a dash for power-loss protection. The slowdown is consistent with a fast write cache filling. The measurements cannot identify the cache design or explain the 24.5 µs result. The [vendor inquiry](biwin-ns200-inquiry.md) asks how this firmware handles flushes, FUA and mapping metadata.

The laptop could miss successful syncs whose acknowledgments were still in transit when power failed. We verified only the records it witnessed. The competing writers generated load and their data was outside the check. Two successful cuts provide evidence for this drive under these conditions, without establishing a general durability guarantee.

## Evidence

The local archives under `flower-cluster/build/benchmark/` include `ssd-biwin-20270101/` for the eight-drive comparison and `biwin-cut-20270101/` for the witness logs, verification results, SMART snapshots, load samples and checksums.

See the [test procedure](ssd-baseline.md) and the archived comparison.csv, baseline.csv, trim.csv and per-drive logs. The continuous result in baseline.csv is one series per drive, repeated alongside each quiet pass.


