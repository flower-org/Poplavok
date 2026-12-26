# Flower performance research plan

**First question: where does the time go once more concurrency stops buying throughput?**
Find the limiting resource for each workload, then raise sustained committed Flow Transitions per
second within a fixed hardware budget. Preserve durability, recovery and bounded tail latency.
Recheck the limit after each improvement. Different components can become limiting at different loads.

## Starting evidence

The [benchmark notes](flower-cluster/docs/benchmark.md) describe the workload and hardware.
The [observer design](flower-cluster/docs/instrumentation.md) defines each measurement.
The following observations came from single MariaDB 11.4.5 trials with observers enabled,
four pickers, capacity 200 each, production heartbeat timings and 2,000 Flows due together.

| Measurement | 20 shared connections per picker | 180 main + 2 heartbeat |
|---|---:|---:|
| Committed Transitions/s | 55.4 | 52.1 |
| Server-wide database transactions/s | 195.2 | 145.5 |
| Acquisition attempts for 2,000 wins | 7,270 | 3,884 |
| Mean save checkout | 506 ms | 29 ms |
| Mean save transaction body | 339 ms | 1,024 ms |
| Mean acquisition transaction body | 352 ms | 2,052 ms |
| Mean save commit phase | 54 ms | 129 ms |
| Replayed steps | 0 | 0 |

**The larger pool moved the wait.** Saves got connections faster and acquisition attempts fell,
yet the backlog drained slightly more slowly. Body time includes client scheduling, session setup,
SQL execution and round trips. These numbers cannot tell us which one slowed down. Both pool size
and heartbeat isolation changed. Repeat with a fixed heartbeat allocation before choosing a pool size.

The earlier host was a four-core, eight-thread i7-8550U with 15.4 GiB RAM and an Intel NVMe SSD.
Java and the databases shared that host. During one Percona trial the host was 87% busy while
the benchmark JVM and both database processes together averaged only 1.37 logical CPUs.
A later spot check saw substantial unrelated process activity. Galera also lost its primary
component during a separate trial. Treat these as reasons to repeat the measurements on a quiet
host. **Database saturation remains unproven.** The disjoint-picker test and controlled pool
sweep below are still open.

## Findings so far

**25 December 2026: randomized order and conditional acquisition.** Details and every trial are in the
[comparison](flower-cluster/docs/benchmark-comparison.md#randomized-order-and-conditional-acquisition-25-december-2026).

| Change | Observed | Decision |
|---|---|---|
| Try each page's candidates in random order | Against the same conditional UPDATE in due order, with 2,000 Flows, it had more attempts and lock waits in all three pairs, and no more throughput (medians 36.2 and 37.2 Flows/s). The thundering herd hypothesis isn't supported for this workload, a burst of Flows all due at once. | Configurable: `shufflePickUpPage`, by default on. Other submission patterns are still to be measured, with `FLOWER_BENCHMARK_SHUFFLE` and one build. |
| Lock a Flow with one conditional `UPDATE` | Total lock wait fell by about 80% or more against shuffle alone, at 20 and at 182 connections, and acquisition transactions got shorter. Throughput rose by 46% and 7% in two pairs at 20 connections, and not measurably at 182. | Adopt: less database work for the same guarantees. Its throughput gain needs more trials. |

**Where the wait went:** at 182 connections, removing most of the lock wait left throughput where it was, so
row locks weren't limiting it there. Save transactions still took longer than at 20 connections. The next
experiments are the pool sweep and the cap on in-flight acquisitions (section 3, step 3), with 2,000 Flows
on a quiet host. The [raw database benchmark](flower-cluster/docs/benchmark-raw.md) is to show how much headroom
the database has. Its quick runs so far, on a busy host, don't: the confirmation on a quiet
host is still to do.

## 1. Make every run diagnosable

Keep the existing observer APIs and safety checks. Build the following additions around the
[benchmark](flower-cluster/src/test/java/com/flower/cluster/ClusterBenchmarkIT.java).
The switches in this section are proposed. The example in section 4 uses only existing settings.

### Benchmark work in implementation order (Opus)

1. **Per-Flow timeline.** Record due time, acquisition acknowledgement, resume, entry to steps
   `b` and `c`, and acknowledgement of the final write. Record timestamps in memory using a
   monotonic clock with a wall-clock anchor for comparison with database and host samples.
   Keep each execution attempt separate so a replay cannot overwrite the first attempt.
   The acquisition event fires before resume. If the harness can only observe the first resumed
   step, report acquisition-to-step time and leave the resume timestamp unavailable.
   Report stage percentiles and due-to-final-acknowledgement in place of the step-c headline.
   Retain step c for historical comparisons. An acknowledgement is a client observation.
   Keep the existing database confirmation for aggregate throughput and flag missing acknowledgements.
   Reconstruct the queue of due Flows awaiting **first** acquisition and the oldest such Flow
   offline. Report unfinished Flows separately. Reconstruct requeued work only where ownership
   changes are observable. This needs no additional per-Flow database reads.
2. **Transaction phases by operation and outcome.** Split checkout, body, commit phase and cleanup.
   Classify lost races, missing locks, deadlock or certification conflicts, hidden rollbacks,
   unknown outcomes and other failures separately. Preserve the transaction outcome alongside
   the reason. Count physical attempts per logical write from the write event. Reconcile totals
   with transaction events. Use the acquisition event for logical results. Never join concurrent
   events by arrival order. Exclude phases never entered. Commit timing starts at guard savepoint
   release, which can fail before COMMIT is sent.
3. **Database timeline.** Once per second, use each member's existing monitoring pool, separate
   from the pickers. Write a CSV with the phase markers and counters below. Record actual sample
   times, failed reads and gaps. Skip overlapping polls. Measure sampler overhead separately.
   Use boundary snapshots for whole-window totals, even if a periodic sample misses the boundary.
4. **Experiment switches.** Print the effective values in each report. Preserve today's defaults
   and verify that turning each switch off reproduces the original behavior.

| Proposed control | Scope and baseline | Verification |
|---|---|---|
| Prepared-statement cache | Benchmark connection options, off by default. Apply consistently to picker pools and record cache size. | Compare prepares per execute, command volume, throughput and p99 with the same pool sizes. Exercise eviction and reconnects. Flower applications configure their own pools. Publish tuning advice. |
| Disjoint Flow-key ranges | Package-private diagnostic for the benchmark. Default to the shared candidate set. | Cover every key exactly once, check the query plan and confirm that competing acquisitions disappear. Keep static partitioning out of the public API. |
| In-flight acquisitions per picker | Experimental limit independent of page size and `maxRunning`. Default to no additional limit. | Track peak in-flight transactions across pages. Refill slots as attempts settle, including failures. Available as `maxConcurrentAcquisitions(n)`, and `FLOWER_BENCHMARK_ACQUISITION_CONCURRENCY` for the benchmark; change the default only after a repeatable gain. |

### Run environment and independent measurements (Codex)

Prepare a quiet host, record the hardware and software configuration, sample host activity on
every trial, then run the paired baselines and experiments in section 3. Use separate JFR runs
to investigate CPU, allocation, GC and scheduling. Align the host and database timelines before
interpreting stalls.

Collect the following automatically in the benchmark harness or an external runner. Keep profilers
and verbose SQL tracing for separate diagnostic repetitions. Record missing measurements explicitly.

| Layer | Capture |
|---|---|
| Host | Per-process CPU for the test JVM and each server, total CPU, runnable tasks, context switches, CPU and memory pressure, swap activity, CPU frequency and throttling |
| Storage | Physical device, read/write IOPS, queue depth, write and flush latency, busy time, InnoDB fsyncs, redo log waits and buffer pool misses |
| Database | Active and connected sessions, peak connections, lock wait count and time, sampled blocker and waiter SQL, rows examined, statement time and execution plans |
| Galera | Per-member readiness, primary status, membership changes, receive and send queues, flow-control pause fraction, certification failures and brute-force aborts |
| JVM and Vert.x | Allocation rate, GC pauses, CPU profiles, event-loop scheduling delay, time from reply to callback, checkpoint serialization and copying |
| Flower | Pick-up rounds, candidates read, attempts by outcome, write retries, releases, queue age, heartbeat deadlines, ownership losses, replays and reservations |

Sample host and server gauges every second from before seeding through shutdown. Mark seeding,
due time, database-confirmed finish and observer settlement on the same timeline. Take counter
deltas over the actual sample interval. Capture a quiet interval before each run. Identify servers
by host **and port**. Report CPU in logical cores as well as percent of the whole machine.

### Prepared statements and protocol cost

The current [connection helper](flower-mysql-transactions/src/testFixtures/java/com/flower/mysql/transactions/TestDatabases.java)
leaves the Vert.x prepared-statement cache off. In a 104-second sample inside the earlier Percona
capacity-50 run, member 1 recorded 30,243 prepares and 29,999 executes. Member 2 recorded 30,537
prepares and 30,272 executes. This supports testing reuse. It does not quantify the time saved.

Start with per-member deltas for `Questions`, `Com_stmt_prepare`, `Com_stmt_execute` and
`Com_stmt_close`. Report each per completed Flow in the workload and the prepare/execute ratio
when executions are nonzero. Keep the counters separate. They overlap and include server-wide
activity, including monitoring queries. Flag resets or restarts. Collecting them adds no proxy hop.

An uncached prepared query normally needs a prepare reply and an execute reply. Statement close
has no reply. Server totals cannot show which commands were sequential or which operation issued
them. Run a separate proxy trace to attribute waits to acquisition, checkpoint and finalization.
Include losing attempts in total cost per completed Flow. Keep traced runs out of throughput pairs.

## 2. Locate the bottleneck

On a quiet host, start with standalone MariaDB. Use the same Flow payload, checkpoint policy,
durability settings and hardware for both sides of each comparison. Change one variable per pair.
Plot throughput, p99 completion latency and the suspected wait together as concurrency rises.
Investigate the first point where throughput flattens while latency continues to grow.

| Hypothesis | Controlled test | Evidence that would support it |
|---|---|---|
| Other processes or host limits | Repeat on an idle host, then separate the client and database hosts while recording network latency | Unattributed CPU, pressure or swapping falls and throughput recovers. If the limit persists, inspect the busy process or core. |
| Pickers race for the same rows | Compare the current query with disjoint Flow-key ranges at equal capacity and pool size | Losing attempts and lock waits fall **and** throughput rises. If only attempts fall, look beyond acquisition. |
| Connection starvation | Hold two heartbeat slots fixed. Sweep 18, 45, 90 and 180 main connections per picker | Checkout falls and throughput improves without a comparable increase in body or commit time. Otherwise the pool was limiting downstream concurrency. |
| InnoDB contention or expensive SQL | Sample wait chains, identify the blocking statement and index, and compare query plans with realistic table sizes | Waiter time per Flow or rows examined rises at the throughput plateau. A targeted query or concurrency change reduces both cost and elapsed time. |
| Database CPU | Compare server CPU per Flow and per-core saturation at increasing load. Profile hot statements under fixed concurrency | Server CPU or a hot thread saturates. Reducing SQL work raises throughput with the same durability. |
| Storage or redo flushes | Correlate commit tails with flush latency, queue depth and redo waits. Repeat on an isolated durable SSD | Flush stalls align with commit tails and improve on the isolated device. Keep commit durability unchanged. |
| JVM or event-loop delay | Record JFR and event-loop lag. Compare small and large checkpoints and measure serialization separately | CPU samples, allocation, GC or callback delays explain client time while server statement times stay low. |
| Repeated statement preparation | Toggle only the picker connection cache. Compare the same SQL mix after warm-up. | Fewer prepares per execute coincide with shorter transaction bodies and higher throughput. If prepares fall but throughput stays flat, look elsewhere. |
| Protocol round trips | Trace a small representative run, then vary client-to-server latency under controlled conditions | Operation latency grows with the number of sequential replies. Reducing replies cuts elapsed time at fixed load. |
| Galera replication | Compare all pickers on one member with pickers split across two synchronized members | Slowdowns track certification losses, apply queues or flow-control pauses. Treat quorum loss as a separate availability incident. |

**Decision rule.** A high utilization number identifies a candidate. Confirm it by relieving that
specific pressure and measuring the change in useful throughput and tail latency. If throughput
stays flat, record where the wait moved and test the next explanation. Never sum overlapping
transaction durations as wall-clock time. Divide cumulative lock-wait seconds by elapsed seconds
to estimate average concurrent waiters.

## 3. Run the experiments in order

1. **Establish the baseline.** Four pickers, page size 20, 20 shared connections each, capacities
   50 and 200. Pair observers off and on. Repeat with 18 main and two heartbeat connections to
   isolate membership traffic at the same total connection budget.
2. **Remove collisions experimentally.** At capacity 200, give each picker a quarter of the keys.
   Verify coverage and inspect the query plan so extra scans are visible. Static assignment is a
   diagnostic only. If it helps, try preferred ranges with work stealing and verify crash recovery,
   skewed workloads and fairness when a picker joins or leaves.
3. **Find useful concurrency.** Run the pool sweep above, then cap in-flight acquisitions at
   1, 2, 4, 8 and the current unrestricted setting per picker. Keep execution capacity independent.
   Pagination alone cannot cap outstanding transactions. Choose the smallest pool near peak
   throughput that meets the latency and membership targets.
4. **Reduce the measured cost.** Test prepared statement caching first at fixed concurrency.
   Based on section 2, test fewer SQL round trips, indexed candidate selection, smaller checkpoint copies or batched
   acquisitions separately. For batching, measure extra lock duration, rollback scope and fairness.
5. **Validate scaling.** Repeat the promising configurations on MySQL 8.4 and two-member Percona.
   Compare 1, 2, 4 and 8 pickers at a fixed total connection budget before scaling that budget.
   Include mixed step durations, skewed due times, larger state and a growing history of final rows.
6. **Measure sustained capacity.** Add a fixed arrival-rate workload alongside the burst benchmark.
   Increase arrivals in steps through saturation. Hold each load long enough to observe several
   membership cycles and GC activity. Find the highest rate at which backlog and oldest-due age
   stay bounded. Soak the candidate configuration and exercise shutdown, crash and recovery under load.

### Refreshing stale candidates

With a limit on concurrent acquisitions, a page's candidates wait for their turn, and other executors take some
meanwhile. Trying those costs a transaction each and wins nothing. Reading candidates again lets the database
leave out the Flows already owned.

**A smaller page isn't the answer.** With a limit, the next page is read only once the last is used up, so a small
page is fresher. But it also narrows the shuffle, and executors choosing among few Flows collide more. In single
preliminary runs on a busy host, one acquisition at a time and shuffled, a page of 5 lost 1.77 acquisitions per win
and a page of 20 lost 1.67, with 35.9 and 39.8 Flows/s.

`refreshCandidatesAfter(k)`, off by default, sets the choice and the staleness separately: read a large page, shuffle
it, try `k` of its candidates, drop the rest and read again. `FLOWER_BENCHMARK_REFRESH_AFTER` sets it for the
benchmark.

| Where to read from again | For | Against |
|---|---|---|
| The start of the last page (implemented) | Candidates dropped are read again, less those taken since. The cursor still moves on once a page has nothing left to try, so skipped Flows can't hide later ones. | Reads some rows twice. |
| The very first page | Strictest due order, and sees Flows released since. | Flows skipped here (deferred, reserved) fill the page again: it needs a cursor anyway. |
| Only recheck the rest of the page, by key | Cheapest read: primary keys only. | Finds no new candidates, and is itself out of date by the next attempt. |

- **Its cost** is the candidate query. It sorts every due Flow by a computed due time, so it gets slower with the
  backlog, and a small `k` runs it often. Measure its latency and rows examined, not only the losses it saves.
- **Lost Flows can come back.** A plain read still shows a Flow whose winner hasn't committed yet. A round
  remembers the keys it has tried, and skips them.
- **What stays the same:** the conditional UPDATE decides ownership. Refreshing only chooses what to try.
- **Unset, nothing is refreshed.** It's refused without a limit: everything is then tried before a refresh could help.

Compare a page of 100 with and without `k` of 5 and 10, one acquisition at a time and at the best limit, shuffled.
Repeat with a larger backlog, where the candidate query costs more.

### Preferred shards

If the static assignment in experiment 2 helps, try the following on MariaDB before
changing storage backends. Shuffling has limited influence on which Flows compete
when each executor submits almost every candidate in a page. Giving executors
different candidates to try first could reduce duplicate claims.

1. Derive a stable logical shard from each Flow key. For example, divide 256 shards
   among four executors with 64 preferred shards each. These assignments guide
   scheduling only. Every claim still requires transactional acquisition and
   generation checks.
2. Poll preferred shards in due order. Reassign preferences after executor loss
   and allow idle executors to help busy peers. Verify that no shard is stranded
   during reassignment. Per-shard ordering gives no global oldest-first guarantee.
3. Compare shared polling, static assignment and preferred shards with the same
   pool, capacity and in-flight limit. Test both burst and staggered arrivals,
   including a hot shard. Record failed claims per win, lock waits, rows scanned,
   finished Flows/s, oldest-due age, p99 resume latency and recovery time.
4. Test notifications separately. A creator could commit a ready Flow and then
   notify its preferred executor. Drop notifications and verify polling still
   discovers every due Flow.

## 4. Reproduce and judge a run

Use an isolated scratch database. The test drops and recreates its `cluster_bench_` tables.
Follow the [connection setup](flower-cluster/docs/benchmark.md#reproduce-the-run) and run from
the Poplavok root. This example uses production timings and one standalone database.

```sh
unset FLOWER_GALERA_HOST_2 FLOWER_GALERA_PORT_2 FLOWER_BENCHMARK_AGGRESSIVE
export FLOWER_MYSQL_HOST=127.0.0.1 FLOWER_BENCHMARK=1
export FLOWER_BENCHMARK_FLOWS=2000 FLOWER_BENCHMARK_EXECUTORS=4
export FLOWER_BENCHMARK_CAPACITY=200 FLOWER_BENCHMARK_PAGE=20
export FLOWER_BENCHMARK_POOL=20 FLOWER_BENCHMARK_HEARTBEAT_POOL=2
export FLOWER_BENCHMARK_LEAD_SECONDS=120 FLOWER_BENCHMARK_OBSERVERS=1
gradle :flower-cluster:test --rerun --tests com.flower.cluster.ClusterBenchmarkIT
```

The pool setting includes heartbeat slots. Use totals **20, 47, 92 and 182** for the main-pool
sweep. Budget headroom for administration and seeding. At the largest setting the four pickers
alone can use 728 connections. Keep the default 3 s heartbeat and 10 s expiry for comparisons.
Run 250 ms / 5 s stress timings separately with `FLOWER_BENCHMARK_AGGRESSIVE=1`.

- Warm up once and alternate baseline and candidate order across at least three measured pairs.
  Record every trial, including failures. Report median, range and paired differences. Repeat when
  the effect is comparable to run-to-run variation. Flag unrelated load or loss of Galera readiness.
- Measure from common due time to database-confirmed finish. This workload expects 4,000 committed
  Transitions, 6,000 checkpoints and 2,000 finished Flows in the window. Verify 2,001 final rows at
  version 5 including the reference Flow, no remaining resources and settled reservations.
- Cross-check committed writes against database versions and observed acquisitions against executor
  counters. Report server-wide transactions/s separately. They include rollbacks and autocommit
  work. Keep per-member activity separate to avoid counting replicated writes twice.
- Define the workload's p99 completion and recovery targets before comparing changes. Require zero
  unexpected ownership losses or replays during healthy runs. Under injected faults verify that
  stale owners cannot commit, recovery uses the last durable checkpoint and no ownership leaks.
- Preserve the transaction guard, generation fencing, foreign keys and atomic cleanup. Rerun
  hidden rollback, unknown commit outcome, stale owner, voter deletion and cross-member races after
  changing transaction boundaries, statement caching or ownership.

## Deliverables

Keep the raw text and observer CSV from `flower-cluster/build/benchmark/` with the host samples,
configuration, code revision, database settings and trial outcome. Add paired results to
[benchmark-comparison.md](flower-cluster/docs/benchmark-comparison.md) and recommendations to
[benchmark.md](flower-cluster/docs/benchmark.md). For each experiment record the hypothesis,
one change, observed effect, remaining uncertainty and decision to adopt, revise or discard.

For a later Temporal comparison, run equivalent timer-driven workflows with matched durability,
payload, worker and hardware budgets. Compare completed workflows/s, p99 due-to-durable-finish
and CPU-seconds per completion. Each system counts internal transitions differently.
