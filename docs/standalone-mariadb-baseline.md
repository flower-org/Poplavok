# Standalone MariaDB baseline for Flower

This separate workload is optional. Run it only after the [SSD baseline](ssd-baseline.md) is complete and a database window is agreed.


This phase measures the whole host, including JVM, CPU, filesystem and database. Keep the same client placement and network path for every host. The lab runs a local JDK 17 and MariaDB 11.4.5 in a rootless Podman container on each host with `--network=none`. The two processes communicate on the container's loopback interface. Use a fresh anonymous data volume per host, then reuse it across that host's five runs. Keep other databases stopped.

Use a disposable database and account. The harness drops and recreates its benchmark tables. Record Podman version, image ID, volume location, revisions of parent and submodules, Java version and heap. Do not record credentials. The launch below assumes a local amd64 image and a dedicated lab directory containing the compiled Flower test runtime. The inventory in the first report identifies the launcher. If using a source checkout instead, see the Gradle alternative below.

```bash
# Set JDK and LAB to absolute directories on this host.
: "${JDK:?Set JDK}" "${LAB:?Set LAB}"
export MARIADB_PASSWORD=$(openssl rand -hex 20)
podman run -d --pull=never --name storage31 --network=none \
    -v "$JDK:/opt/jdk:ro" -v "$LAB:/opt/bench:rw" \
    -e MARIADB_RANDOM_ROOT_PASSWORD=1 -e MARIADB_DATABASE=storage31 \
    -e MARIADB_USER=bench -e MARIADB_PASSWORD \
    docker.io/library/mariadb:11.4.5 --bind-address=127.0.0.1 \
    --max-connections=500 --innodb-flush-log-at-trx-commit=1 \
    --sync-binlog=1 --innodb-buffer-pool-size=512M
unset MARIADB_PASSWORD
podman exec storage31 healthcheck.sh --connect --innodb_initialized
```

Wait until the health check succeeds. Verify version, flush policy, buffer pool, binary logging off and wsrep off in SQL. Keep the container's environment and initialization log private. Open an interactive shell with `podman exec -it storage31 bash`. Run these commands inside it.

```bash
export FLOWER_MYSQL_PASSWORD="$MARIADB_PASSWORD"
export FLOWER_MYSQL_DATABASE=storage31 FLOWER_MYSQL_USER=bench FLOWER_MYSQL_HOST=127.0.0.1
export FLOWER_BENCHMARK=1 FLOWER_BENCHMARK_WORKLOAD=immediate
export FLOWER_BENCHMARK_EXECUTORS=4 FLOWER_BENCHMARK_CAPACITY=200 FLOWER_BENCHMARK_POOL=20
export FLOWER_BENCHMARK_PAGE=100 FLOWER_BENCHMARK_SHUFFLE=1 FLOWER_BENCHMARK_POLL_MILLIS=1000
export FLOWER_BENCHMARK_PARTITION=interleaved FLOWER_BENCHMARK_ADAPTIVE_OFFSET=-0.5
export FLOWER_BENCHMARK_ACQUISITION_CONCURRENCY=5 FLOWER_BENCHMARK_SUBMIT_CONCURRENCY=16
export FLOWER_BENCHMARK_NOTIFY=all FLOWER_BENCHMARK_PEER_HINTS=1 FLOWER_BENCHMARK_CACHE_STATEMENTS=1
```

Use a fresh JVM and output directory per trial. The order brackets the two unpaced runs with a common offered load.

| Trial | FLOWER_BENCHMARK_SUBMIT_RATE | FLOWER_BENCHMARK_FLOWS | Purpose |
|---|---:|---:|---|
| pilot | 150 | 4500 | Verify setup, exclude from comparisons |
| paced-a | 300 | 27000 | 90 seconds of submissions plus drain |
| unpaced-a | 0 | 36000 | Measure completion throughput |
| unpaced-b | 0 | 36000 | Check repeatability |
| paced-b | 300 | 27000 | Check for drift |

For each row change all three values in the example. Stop on a failed trial and retain the log. The local JUnit launcher expects Run.class, main, test, resources and lib under LAB.

```bash
export FLOWER_BENCHMARK_SUBMIT_RATE=150 FLOWER_BENCHMARK_FLOWS=4500
trial=pilot
mkdir -p /opt/bench/trials
mkdir "/opt/bench/trials/$trial" && cd "/opt/bench/trials/$trial" && \
    /opt/jdk/bin/java -Xms512m -Xmx1536m \
    -cp '/opt/bench:/opt/bench/main:/opt/bench/test:/opt/bench/resources:/opt/bench/lib/*' \
    Run com.flower.cluster.ClusterBenchmarkIT >run.log 2>&1
```

**Gradle alternative.** The lab launcher is an external compiled tool. A fresh checkout can run [ClusterBenchmarkIT](../flower-cluster/docs/benchmark.md) from the parent root with `gradle :flower-cluster:test --rerun --tests com.flower.cluster.ClusterBenchmarkIT`. Use the same variables, a reachable scratch database and a new output archive for each trial. A host JVM with a loopback-published TCP port changes the network path. Label that series separately and repeat all controls.

Capture vmstat every five seconds, device counters before and after each run, and all reports under build/benchmark. Check that one test ran and passed, all Flows finished, each had three committed Transitions and four checkpoints, and there were no repeated steps, unknown outcomes, membership losses or abandoned heartbeats. Flag missing evidence separately. Archive results before removing the dedicated test container and its anonymous volume. From the host, after confirming its name, run `podman stop storage31 && podman rm -v storage31`. The bind-mounted LAB directory remains.

## Reading the database results

Keep individual results and the median for each condition. Report both paced trials' queue sizes at the end of submission, eligibility-to-first-step p99, full window including drain, and Transitions/s. At 300 Flows/s, keeping up yields about 900 Transitions/s, which can hide a faster host's extra capacity. Unpaced throughput measures this particular backlog. Sustainable capacity requires a longer rate sweep and a stable queue.
Investigate a repeatable outlier by swapping one component at a time. For Galera, add peer telemetry and replication metrics in a separate experiment. Do not infer cluster throughput or a drive's failure probability from these samples.

## Partial run on 31 December 2026

The owner stopped the standalone test while the second paced trials were in progress on the AMD hosts. Those three trials are incomplete. Only the first paced trial is compared below. No claim about sustained capacity follows from this series.

## Application workload

Each host ran one standalone MariaDB 11.4.5 and a local Temurin 17.0.21.1+2 benchmark JVM inside the same network-isolated rootless Podman 5.4.2 container. Each trial started a fresh JVM with a 512 MiB initial heap and a 1,536 MiB maximum. The database stayed up between trials, with a 512 MiB InnoDB buffer pool, flush at commit set to 1, sync_binlog set to 1, binary logging off and wsrep off. The image ID begins de2083646aa3.

Parent 6b623b3 and flower-cluster 337c676. The existing compiled lab runtime was copied from big50. The benchmark class matched the local build byte for byte. The four hosts used the same launcher and benchmark class hashes. The comparison covers whole systems. A different CPU, disk or client placement can affect the outcome.

### Why the first-step delay differs

At the same 300 Flows/s, the first run shows a startup queue on all three AMD machines. Each reached its peak roughly 26 seconds into submission and had at most six waiting by the 60-second sample. The i5 had already cleared its much smaller initial queue by the 15-second sample.

| Host | Peak waiting | Seconds to peak | Waiting at 30 s | Waiting at 60 s | CPU idle | CPU I/O wait |
|---|---:|---:|---:|---:|---:|---:|
| big50 | 2,636 | 25.9 | 2,562 | 6 | 1.0% | 0.0% |
| big51 | 2,537 | 26.0 | 2,406 | 4 | 0.8% | 0.0% |
| big52 | 2,790 | 26.3 | 2,754 | 3 | 1.0% | 0.0% |
| big53 | 142 | 1.4 | 1 | 0 | 14.8% | 3.8% |

Queue samples use the benchmark clock. CPU percentages average five vmstat samples covering roughly seconds 5–30 after launching the first measured JVM on each host. The AMD processors had almost no idle time and averaged 24–28 runnable tasks on four cores. The similarity between the Samsung and WD hosts despite their different small-write costs supports a CPU bottleneck during startup. The measurements do not separate Java compilation, database work and thread scheduling. I/O wait alone cannot rule out storage delays.

The two tests ask different questions. Busy database traffic gives the Intel drive few long idle gaps, while the spaced file test deliberately inserts those gaps. Neither measurement explains last night's 322 ms figure on its own.
