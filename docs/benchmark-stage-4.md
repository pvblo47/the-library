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

The after session used commit `a071138` from 2026-12-03T01:46:24-03:00 through 2026-12-03T02:15:19-03:00 (America/Santiago). It ran on the same Windows build, CPU, and tool versions. Available memory was 2.81 GiB before the after session versus 3.51 GiB before the baseline. Each server JVM again used `-Xms512m -Xmx512m`.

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

The after session verified the fixture, CSV, and plan hashes against the baseline and ran the same workload against the default page. The installed after JAR SHA-256 is `1c7ca92b90400b5d4b8814b4aea91c20d3f8db4a40471f17a6ac51849afc882b`. Both database hashes were verified again at the end. The last server cleanup returned a nonzero status after the samples were saved. An independent check confirmed the JVM had exited and both ports were free.

Each complete row gives minimum / median / maximum across three error-free runs.

### JMeter GET /books

| Concurrency | Valid runs | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) | Mean received bytes | Error rate (%) |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 3/3 | 2.25 / 3.47 / 3.64 | 2 / 2 / 3 | 4 / 5 / 8.3 | 10.52 / 16 / 73.4 | 463 / 463 / 463 | 0 / 0 / 0 |
| 10 | 3/3 | 1.27 / 1.31 / 1.32 | 8.5 / 10 / 10 | 87 / 92 / 92 | 87 / 92 / 92 | 463 / 463 / 463 | 0 / 0 / 0 |
| 50 | 3/3 | 1.7 / 2.04 / 2.08 | 142.5 / 160 / 203.5 | 441.75 / 789.75 / 798.6 | 479.99 / 815.99 / 1,175.75 | 463 / 463 / 463 | 0 / 0 / 0 |
| 100 | 0/3 | — | — | — | — | — | — |

### Apache Bench GET /books

| Concurrency | Valid runs | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) | Response body bytes | Error rate (%) |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 3/3 | 446.02 / 507.52 / 687.35 | 2 / 2 / 2 | 2 / 3 / 4 | 3 / 9 / 11 | 330 / 330 / 330 | 0 / 0 / 0 |
| 10 | 3/3 | 771.99 / 913.09 / 1,081.15 | 2 / 2 / 4 | 50 / 53 / 62 | 87 / 91 / 116 | 330 / 330 / 330 | 0 / 0 / 0 |
| 50 | 3/3 | 273.37 / 359.6 / 542 | 2 / 4 / 8 | 78 / 190 / 418 | 2,715 / 3,288 / 3,900 | 330 / 330 / 330 | 0 / 0 / 0 |
| 100 | 3/3 | 466.13 / 500.76 / 704.25 | 20 / 35 / 88 | 546 / 556 / 571 | 2,073 / 2,080 / 3,399 | 330 / 330 / 330 | 0 / 0 / 0 |

Excluded attempts and warm-ups with errors:

- Concurrency 100, jmeter-warmup. 4,486 of 4,832 samples failed with connection refusals (92.84%). [console.txt](bench/after/excluded/c100-jmeter-warmup/console.txt), [warmup-c100.jtl](bench/after/excluded/c100-jmeter-warmup/warmup-c100.jtl)
- Concurrency 100, jmeter-1-attempt1. 8,124 of 8,448 samples failed with connection refusals (96.16%). [console.txt](bench/after/excluded/c100-jmeter-1-attempt1/console.txt), [results-c100-run1.jtl](bench/after/excluded/c100-jmeter-1-attempt1/results-c100-run1.jtl)
- Concurrency 100, jmeter-1-attempt2. 5,563 of 5,908 samples failed with connection refusals (94.16%). [console.txt](bench/after/excluded/c100-jmeter-1-attempt2/console.txt), [results-c100-run1.jtl](bench/after/excluded/c100-jmeter-1-attempt2/results-c100-run1.jtl)
- Concurrency 100, jmeter-1-attempt3. 3,859 of 4,164 samples failed with connection refusals (92.68%). [console.txt](bench/after/excluded/c100-jmeter-1-attempt3/console.txt), [results-c100-run1.jtl](bench/after/excluded/c100-jmeter-1-attempt3/results-c100-run1.jtl)

## 8. Comparison

At 50 threads, median p95 changed from 7,537.2 ms to 789.75 ms. The difference was 6,747.45 ms, or 89.52%. The baseline spread was 553 ms. The after spread was 356.85 ms. The reduction meets both acceptance criteria. At the same concurrency, median throughput changed from 1.67 to 2.04 requests/s and mean received bytes fell from 83,057 to 463 per response.

### JMeter medians

| Concurrency | RPS before | RPS after | p95 before (ms) | p95 after (ms) | Mean received bytes before | Mean received bytes after |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 3.19 | 3.47 | 76 | 5 | 83,057 | 463 |
| 10 | 1.21 | 1.31 | 1,550 | 92 | 83,057 | 463 |
| 50 | 1.67 | 2.04 | 7,537.2 | 789.75 | 83,057 | 463 |
| 100 | — | — | — | — | — | — |

### Apache Bench medians

| Concurrency | RPS before | RPS after | p95 before (ms) | p95 after (ms) | Response body bytes before | Response body bytes after |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 18.4 | 507.52 | 71 | 3 | 82,888 | 330 |
| 10 | 10.99 | 913.09 | 1,028 | 53 | 82,888 | 330 |
| 50 | 9.3 | 359.6 | 6,036 | 190 | 82,888 | 330 |
| 100 | 7.94 | 500.76 | 17,541 | 556 | 82,888 | 330 |

![JMeter throughput before and after pagination](bench/after/jmeter-throughput.png)

![JMeter p95 latency before and after pagination](bench/after/jmeter-p95.png)

The charts show medians and minimum-to-maximum ranges for levels with three valid runs. The JMeter baseline is incomplete at 100 threads, so there is no paired comparison there.

## 9. Threats to validity

- The load generators and service share one host. CPU and memory contention can affect latency at higher concurrency.
- Available RAM was below the PDF’s 4 GB prerequisite in both sessions and lower in the after session. Other desktop activity was not controlled.
- The OS file cache could persist across levels. Load generation and previous requests can change JIT and cache state.
- Apache Bench sends one endpoint repeatedly. JMeter mixes four samplers. Compare each tool with its own after measurements using the same request mix and byte definition.
- Overdue responses depend on the application date. Reuse the hashed fixture and check its overdue count before measuring again.

## 10. Conclusion

Pagination met both latency criteria at the primary comparison level. The JMeter comparison covers 1, 10, and 50 threads. At 100 threads, both series remain incomplete under the required zero ramp-up.

### Architecture error status

- **Error 19 — No performance baseline (partially addressed).** Apache Bench has three valid baseline runs at every level. JMeter has three at 1, 10, and 50 threads. The required protocol remains incomplete because JMeter produced zero valid runs at 100 threads in both series. [Baseline results](#5-baseline-results) · [After results](#7-after-results)
- **Error 20 — Unbounded result set (fixed).** `GET /books` orders books by ID and applies the limit and offset in SQLite. The focused HTTP test checks the default page, ordered results, empty pages, and invalid parameters. [SQL pagination](../src/main/java/cl/ucn/disc/arqsist/library/dao/OrmLiteBookDao.java#L28) · [BookPaginationTest](../src/test/java/cl/ucn/disc/arqsist/library/BookPaginationTest.java#L34)
- **Error 21 — No response compression (not reproduced).** The baseline pilot received `Content-Encoding: gzip` from `GET /books` when it requested gzip. [Pilot gzip check](prompts-stage-4.md#increment-2---apache-bench-ladder-and-jmeter-pilot)
- **Error 22 — No read cache (open).** Pagination was the only technique added. Each catalog page request still queries SQLite for the count and page contents. [BookService.listPage](../src/main/java/cl/ucn/disc/arqsist/library/service/BookService.java#L45)

## Appendix: raw evidence

| Concurrency | Apache Bench output | JMeter JTL | JMeter dashboard |
| ---: | --- | --- | --- |
| 1 | [Run 1](bench/baseline/ab-books-c1-run1.txt), [Run 2](bench/baseline/ab-books-c1-run2.txt), [Run 3](bench/baseline/ab-books-c1-run3.txt) | [Run 1](bench/baseline/results-c1-run1.jtl), [Run 2](bench/baseline/results-c1-run2.jtl), [Run 3](bench/baseline/results-c1-run3.jtl) | [Run 1](bench/baseline/report-c1-run1/index.html), [Run 2](bench/baseline/report-c1-run2/index.html), [Run 3](bench/baseline/report-c1-run3/index.html) |
| 10 | [Run 1](bench/baseline/ab-books-c10-run1.txt), [Run 2](bench/baseline/ab-books-c10-run2.txt), [Run 3](bench/baseline/ab-books-c10-run3.txt) | [Run 1](bench/baseline/results-c10-run1.jtl), [Run 2](bench/baseline/results-c10-run2.jtl), [Run 3](bench/baseline/results-c10-run3.jtl) | [Run 1](bench/baseline/report-c10-run1/index.html), [Run 2](bench/baseline/report-c10-run2/index.html), [Run 3](bench/baseline/report-c10-run3/index.html) |
| 50 | [Run 1](bench/baseline/ab-books-c50-run1.txt), [Run 2](bench/baseline/ab-books-c50-run2.txt), [Run 3](bench/baseline/ab-books-c50-run3.txt) | [Run 1](bench/baseline/results-c50-run1.jtl), [Run 2](bench/baseline/results-c50-run2.jtl), [Run 3](bench/baseline/results-c50-run3.jtl) | [Run 1](bench/baseline/report-c50-run1/index.html), [Run 2](bench/baseline/report-c50-run2/index.html), [Run 3](bench/baseline/report-c50-run3/index.html) |
| 100 | [Run 1](bench/baseline/ab-books-c100-run1.txt), [Run 2](bench/baseline/ab-books-c100-run2.txt), [Run 3](bench/baseline/ab-books-c100-run3.txt) | Pending valid runs | Pending valid runs |

The concurrency-100 diagnostic JTL files are in [excluded attempts](bench/baseline/excluded/).
[JMeter plan](bench/library.jmx) and [fixture book IDs](bench/book-ids.csv).

### After evidence

| Concurrency | Apache Bench output | JMeter JTL | JMeter dashboard |
| ---: | --- | --- | --- |
| 1 | [Run 1](bench/after/ab-books-c1-run1.txt), [Run 2](bench/after/ab-books-c1-run2.txt), [Run 3](bench/after/ab-books-c1-run3.txt) | [Run 1](bench/after/results-c1-run1.jtl), [Run 2](bench/after/results-c1-run2.jtl), [Run 3](bench/after/results-c1-run3.jtl) | [Run 1](bench/after/report-c1-run1/index.html), [Run 2](bench/after/report-c1-run2/index.html), [Run 3](bench/after/report-c1-run3/index.html) |
| 10 | [Run 1](bench/after/ab-books-c10-run1.txt), [Run 2](bench/after/ab-books-c10-run2.txt), [Run 3](bench/after/ab-books-c10-run3.txt) | [Run 1](bench/after/results-c10-run1.jtl), [Run 2](bench/after/results-c10-run2.jtl), [Run 3](bench/after/results-c10-run3.jtl) | [Run 1](bench/after/report-c10-run1/index.html), [Run 2](bench/after/report-c10-run2/index.html), [Run 3](bench/after/report-c10-run3/index.html) |
| 50 | [Run 1](bench/after/ab-books-c50-run1.txt), [Run 2](bench/after/ab-books-c50-run2.txt), [Run 3](bench/after/ab-books-c50-run3.txt) | [Run 1](bench/after/results-c50-run1.jtl), [Run 2](bench/after/results-c50-run2.jtl), [Run 3](bench/after/results-c50-run3.jtl) | [Run 1](bench/after/report-c50-run1/index.html), [Run 2](bench/after/report-c50-run2/index.html), [Run 3](bench/after/report-c50-run3/index.html) |
| 100 | [Run 1](bench/after/ab-books-c100-run1.txt), [Run 2](bench/after/ab-books-c100-run2.txt), [Run 3](bench/after/ab-books-c100-run3.txt) | No valid runs | No valid runs |
