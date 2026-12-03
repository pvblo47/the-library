# REST API Performance Report

## 1. Objective and hypothesis

Establish how the REST application serves GET /books as concurrency rises. Measure throughput, tail latency, response size, and errors. Use the baseline to test the pagination hypothesis in section 6.

## 2. Environment

| Item | Value |
| --- | --- |
| OS | Microsoft Windows 11 Pro, build 26200 |
| CPU | AMD Ryzen 3 1300X Quad-Core Processor, 4 cores and 4 logical processors |
| RAM | 15.92 GiB installed, 3.51 GiB available before testing |
| Java | Eclipse Temurin 21.0.12.1 |
| Gradle | 9.7.1 wrapper. No Gradle daemons were running after the stop command. |
| Application JVM flags | `-Xms512m -Xmx512m`, verified on each listening process |
| Javalin | 7.2.3 |
| JMeter | 5.6.3, CLI mode |
| Apache Bench | Apache Lounge HTTP Server 2.4.71 Win64 bundle. The `ab -V` banner reports 2.3. |
| Dataset | 10,000 books, 1,000 members, 5,000 loans and 1,000 reservations |
| Target | `http://127.0.0.1:7070`, client and server on the same machine |
| Server build | Installed distribution from commit `9b78c06` |
| Session | 2026-12-02T17:40:01-03:00 through 2026-12-02T18:48:25-03:00 (America/Santiago) |

## 3. Dataset

SQLite contained 5,000 open loans, including 1,000 overdue on the measurement date. All 10,000 CSV IDs matched the persisted book IDs. The fixture, plan, CSV, installed application JAR, and demo database retained their hashes throughout the measurements.

| Input | SHA-256 |
| --- | --- |
| `database-bench.db` | `f2207122a9771f77afb11c60083ad1b140c4c38a83f8c78a35e69e33eaf922d9` |
| `docs/bench/library.jmx` | `50534feeb91f5dfa86414b46b05502ce412575023d8cf7ce8ca289c77d8e6dae` |
| `docs/bench/book-ids.csv` | `08afb58208e603bee91801cf22bbd827d19e4f357ef12ae1adde0086d2e12808` |
| `build/install/library/lib/library-2.0.4.jar` | `bb6ed2a3c2ab31c711213758e17d80b5997080c055c9b43ea7ac409f3ddf4414` |

## 4. Method

For each level (1, 10, 50, and 100), the installed Git Bash launcher started a fresh application with `DB_URL=jdbc:sqlite:database-bench.db`. Its JVM heap flags and listener were verified. An Apache Bench warm-up (500 requests, concurrency 10) and a JMeter warm-up (60 seconds at the target concurrency) ran before the measured runs. Both warm-ups were excluded from the reported results. The measured sequence was JMeter followed by Apache Bench. The tools ran sequentially. Each server stopped and released its ports before the next level.

JMeter used the saved plan, zero ramp-up, a 60-second schedule, and all four REST samplers. Apache Bench sent 2,000 requests per measured run to GET /books. Both tools used keep-alive and requested gzip. The pilot verified that the server already applies gzip when requested.

JMeter sample counts and errors were checked against the JTL. The GET /books row was verified by recomputing its percentiles, throughput over its sampling window, and mean received bytes. The JTL URLs confirmed numeric book IDs for the detail sampler. Apache Bench results were accepted only for the full request count with no failed or non-2xx responses.

```text
ab -k -n 500 -c 10 -H "Accept-Encoding: gzip" http://127.0.0.1:7070/books
ab -k -n 2000 -c N -H "Accept-Encoding: gzip" http://127.0.0.1:7070/books
jmeter.bat -n -t docs/bench/library.jmx -Jhost=127.0.0.1 -Jthreads=N -Jramp=0 -Jduration=60 -Jjmeter.save.saveservice.url=true -l <JTL> -e -o <dashboard>
```

## 5. Baseline results

Each complete row gives the minimum / median / maximum of three successful runs. JMeter uses the GET /books transaction row. Its byte value is the mean of the JTL received byte counts, which include response overhead. Apache Bench measures the compressed response body length.

### JMeter GET /books

| Concurrency | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) | Mean received bytes | Error rate (%) |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 3.16 / 3.19 / 3.22 | 53 / 53 / 53 | 75 / 76 / 78.2 | 114.26 / 125.19 / 144.84 | 83,057 / 83,057 / 83,057 | 0 / 0 / 0 |
| 10 | 1.21 / 1.21 / 1.26 | 1,073.5 / 1,100.5 / 1,208.5 | 1,546.8 / 1,550 / 1,617.5 | 1,741 / 1,943 / 2,249 | 83,057 / 83,057 / 83,057 | 0 / 0 / 0 |
| 50 | 1.67 / 1.67 / 1.72 | 5,554 / 5,952.5 / 6,056.5 | 7,306 / 7,537.2 / 7,859 | 8,178.61 / 8,963.28 / 9,816.14 | 83,057 / 83,057 / 83,057 | 0 / 0 / 0 |
| 100 | Incomplete (0/3 valid) | — | — | — | — | — |

### Apache Bench GET /books

| Concurrency | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) | Response body bytes | Error rate (%) |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 17.96 / 18.4 / 20.93 | 44 / 51 / 52 | 62 / 71 / 73 | 95 / 113 / 116 | 82,888 / 82,888 / 82,888 | 0 / 0 / 0 |
| 10 | 10.81 / 10.99 / 11.12 | 923 / 925 / 940 | 1,027 / 1,028 / 1,042 | 1,071 / 1,083 / 1,084 | 82,888 / 82,888 / 82,888 | 0 / 0 / 0 |
| 50 | 9.21 / 9.3 / 9.37 | 5,366 / 5,413 / 5,467 | 6,020 / 6,036 / 6,110 | 6,229 / 6,270 / 6,310 | 82,888 / 82,888 / 82,888 | 0 / 0 / 0 |
| 100 | 7.39 / 7.94 / 8.81 | 11,415 / 12,110 / 13,602 | 12,977 / 17,541 / 17,948 | 13,470 / 19,969 / 19,981 | 82,888 / 82,888 / 82,888 | 0 / 0 / 0 |

A complete JMeter row for concurrency 100 requires three error-free runs. Invalid attempts are excluded from the table.

The first concurrency-100 session was stopped after the discarded JMeter warm-up reported 66 connection refusals across 420 samples. A fresh server repeated both warm-ups with the same settings. The second JMeter warm-up reported 5,862 unsuccessful samples out of 6,212, so it also yielded no baseline data. A later check confirmed the second JVM still listening. Rejections in the two measured attempts examined during the run occurred within the first 10 seconds.

Excluded attempts:

- Concurrency 100, jmeter, run 1, attempt 1. 103/472 unsuccessful JMeter samples; first response Non HTTP response code: org.apache.http.conn.HttpHostConnectException: Non HTTP response message: Connect to 127.0.0.1:7070 [/127.0.0.1] failed: Connection refused: connect
- Concurrency 100, jmeter, run 1, attempt 2. 2968/3320 unsuccessful JMeter samples; first response Non HTTP response code: org.apache.http.conn.HttpHostConnectException: Non HTTP response message: Connect to 127.0.0.1:7070 [/127.0.0.1] failed: Connection refused: connect
- Concurrency 100, jmeter, run 1, attempt 3. 3118/3440 unsuccessful JMeter samples; first response Non HTTP response code: org.apache.http.conn.HttpHostConnectException: Non HTTP response message: Connect to 127.0.0.1:7070 [/127.0.0.1] failed: Connection refused: connect

## 6. Technique and configuration

The baseline JMeter row for GET /books at concurrency 50 recorded 7,537.2 ms median p95 and 83,057 mean received bytes per response. Pagination bounds the number of books read from SQLite and serialized for each response. GET /books now returns up to 20 books by default, ordered by ID, with the page metadata and total catalog count. The hypothesis is that the median p95 at concurrency 50 will fall by at least 20% to 6,029.76 ms or less. The reduction must also exceed the measured run spread. Report throughput and received bytes alongside p95 in the after series.

## 7. After results

Pending the after measurements.

## 8. Comparison

Pending the after measurements and the throughput and p95 charts.

## 9. Threats to validity

- The load generators and service share one host. CPU and memory contention can affect latency at higher concurrency.
- Available RAM before the run was below the PDF’s 4 GB prerequisite. Other desktop activity was not controlled during the session.
- The OS file cache could persist across levels. Load generation and previous requests can change JIT and cache state.
- Apache Bench sends one endpoint repeatedly. JMeter mixes four samplers. Compare each tool with its own after measurements using the same request mix and byte definition.
- Overdue responses depend on the application date. Reuse the hashed fixture and check its overdue count before measuring again.

## 10. Conclusion

The baseline records the valid runs and identifies the remaining concurrency-100 measurement gap. The effect of an improvement will be evaluated after the second series.

## Appendix: raw evidence

| Concurrency | Apache Bench output | JMeter JTL | JMeter dashboard |
| ---: | --- | --- | --- |
| 1 | [Run 1](bench/baseline/ab-books-c1-run1.txt), [Run 2](bench/baseline/ab-books-c1-run2.txt), [Run 3](bench/baseline/ab-books-c1-run3.txt) | [Run 1](bench/baseline/results-c1-run1.jtl), [Run 2](bench/baseline/results-c1-run2.jtl), [Run 3](bench/baseline/results-c1-run3.jtl) | [Run 1](bench/baseline/report-c1-run1/index.html), [Run 2](bench/baseline/report-c1-run2/index.html), [Run 3](bench/baseline/report-c1-run3/index.html) |
| 10 | [Run 1](bench/baseline/ab-books-c10-run1.txt), [Run 2](bench/baseline/ab-books-c10-run2.txt), [Run 3](bench/baseline/ab-books-c10-run3.txt) | [Run 1](bench/baseline/results-c10-run1.jtl), [Run 2](bench/baseline/results-c10-run2.jtl), [Run 3](bench/baseline/results-c10-run3.jtl) | [Run 1](bench/baseline/report-c10-run1/index.html), [Run 2](bench/baseline/report-c10-run2/index.html), [Run 3](bench/baseline/report-c10-run3/index.html) |
| 50 | [Run 1](bench/baseline/ab-books-c50-run1.txt), [Run 2](bench/baseline/ab-books-c50-run2.txt), [Run 3](bench/baseline/ab-books-c50-run3.txt) | [Run 1](bench/baseline/results-c50-run1.jtl), [Run 2](bench/baseline/results-c50-run2.jtl), [Run 3](bench/baseline/results-c50-run3.jtl) | [Run 1](bench/baseline/report-c50-run1/index.html), [Run 2](bench/baseline/report-c50-run2/index.html), [Run 3](bench/baseline/report-c50-run3/index.html) |
| 100 | [Run 1](bench/baseline/ab-books-c100-run1.txt), [Run 2](bench/baseline/ab-books-c100-run2.txt), [Run 3](bench/baseline/ab-books-c100-run3.txt) | Pending valid runs | Pending valid runs |

The concurrency-100 diagnostic JTL files are in [excluded attempts](bench/baseline/excluded/).
[JMeter plan](bench/library.jmx) and [fixture book IDs](bench/book-ids.csv).
