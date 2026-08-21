# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A CLI tool ("Midrange Scraper") that parses a static, MHonArc-generated HTML mailing-list
archive on disk and indexes the messages into a self-hosted Meilisearch instance, so
archive.midrange.com can be searched. An embedded H2 database tracks per-list indexing
progress to support incremental updates.

## Build & test

- Build: `./gradlew build`
- Run all tests: `./gradlew test`
- Run a single test class: `./gradlew test --tests "com.midrange.scraper.PageScraperTest"`
- Run a single test method: `./gradlew test --tests "com.midrange.scraper.PageScraperTest.testBasicParse"`
- Build the runnable jar: `./gradlew jar` — output lands at the repo root as
  `midrange-scraper.jar` (see the `archiveFileName` override in `build.gradle`), not in
  `build/libs`.
- Requires JDK 25 (declared as a Java toolchain in `build.gradle`). Lombok is wired up manually
  via `compileOnly`/`annotationProcessor` (and the `test*` equivalents), not via a plugin.
- `./gradlew deploy` builds the jar and scp's it to the list server; the target host/user come
  from `deploy.properties`, which is developer-local (see `deploy-example.properties`).

Tests (`src/test/java/com/midrange/scraper/PageScraperTest.java`) currently read fixture HTML
from a hardcoded absolute path (`/Users/david/archives/html`), i.e. a real local copy of the
archive — they are not hermetic/self-contained.

## Running the CLI

`java -jar midrange-scraper.jar <command> [options]`, or via Gradle during development.

Commands (JCommander, wired in `IndexerCli`):
- `all` — full reindex of the entire archive (`IndexAll`)
- `new` — incremental reindex of only new messages since last run, via each list's RSS feed
  (`IndexNew`); `--clean` wipes the H2 "last processed" state first
- `show` — print the last processed month/message per list (`IndexerShow`)

Global options: `--help`/`-h`, `--verbose`/`-v` (sets root logger to TRACE), `--test`/`-t`
(test mode — skips waiting for Meilisearch task completion, index compaction, and snapshotting).

Only one scraper session may run at a time: `IndexerCli` takes an exclusive file lock on
`indexer.lock` in the working directory and throws `LockException` if another run is active.

## Configuration

Runtime config is read from a `.env` file in the working directory (not a classpath resource)
by `AbstractIndexer`, using `java.util.Properties`-style `key=value` parsing: `search_url` and
`admin_key` (Meilisearch host + admin API key), `search_key`, `start_dir` (root of the on-disk
HTML archive), `base_url` (public URL prefix the archive is served under, used to map RSS
entry links back to local file paths). See `.env.example` for the expected keys. `.env` is
gitignored and contains live credentials — treat it as sensitive.

A local Meilisearch instance can be run via `docker/docker-compose.yml` (`docker compose up`
from `docker/`, with `MEILI_MASTER_KEY` set in `docker/.env`).

`scripts/*.sh` are operational helpers for the production Meilisearch host (snapshotting,
copying snapshots, restarting/upgrading the container) — they run over SSH against remote
infra, not part of the local build.

## Archive layout the scraper expects

Under `start_dir`: `<listname>/<YYYYMM>/msgNNNNN.html`, e.g.
`midrange-l/202601/msg00001.html`. Sentinel files gate what gets processed:
- `msgcount.json` in a list directory marks that list as indexable (`isIndexable`)
- `date.html` in a `YYYYMM` directory marks that month as indexable (`isIndexableMonthDir`,
  also requires the directory name to match `\d{6}`)
- `maillist.rss` in a list directory is the feed `IndexNew` reads to discover new messages

## Architecture

- `IndexerCli` — entry point. Parses args, acquires the lock, builds one of the three
  `Indexer` implementations, runs it, times it, and cleans up.
- `Indexer` (interface) / `AbstractIndexer` (shared base) — `AbstractIndexer` owns the lazily
  created Meilisearch `Client`/`Index`, the `PageParser`, the `PersistenceManager`, and
  config loaded from `.env`. Since Meilisearch operations are async, it
  provides `waitForTask`/`waitForTasks` polling helpers, `cancelTasks`, `compactIndex`
  (triggered above `Constants.MAX_FRAGMENTATION`), and `indexPages` (batches `Page`s into a
  single `addDocuments` call and records progress via `PersistenceManager`).
- `IndexAll` — full reindex. Builds a fresh `temp_lists` index (settings from
  `ConfigurationData`), walks every indexable list/month directory, parses and batch-indexes
  every message file, recreates the H2 schema, then atomically swaps `temp_lists` into
  `lists`, compacts, and triggers a Meilisearch snapshot. Skipped in test mode after the
  parse/count pass (no writes, no swap/snapshot).
- `IndexNew` — incremental reindex. For each list, parses `maillist.rss`, maps entry links
  back to local file paths via `base_url`/`start_dir`, filters out entries already covered by
  H2's last-processed month/message per list, and indexes only the remainder. No index swap.
- `IndexerShow` — read-only report of H2's last-processed state per list.
- `PageParser` — parses one MHonArc message HTML file into a `Page`: subject
  (`h1#msgsubject`), `from`/`date` headers (`table#header-table`), and body (`#msgbody` with
  `blockquote`/`a`/`br` stripped and MHonArc `<!--X-...-->` comments removed). Author names
  are sanitized to strip the email address; falls back to the local part of the address if
  nothing readable remains.
- `DateParser` — singleton holding an ordered list of `DateTimeFormatter`s (most-frequently-used
  first) plus a large table of regex-based normalizations for timezone abbreviations and
  malformed offsets, needed because the archive spans decades of mail clients with
  inconsistent `Date` header formats. Dates that still fail to parse are logged to
  `bad-dates.txt` (deleted at the start of every full reindex) and mapped to
  `DateParser.INVALID_DATE`.
- `Page` (record, in `model`) — derives `listname`/`month`/`year`/`messageNumber`/`sequence`
  from its own relative URL via regex rather than storing them separately; `key()` is the
  Meilisearch document ID.
- `PersistenceManager` — embedded H2 (`listinfo.mv.db`, file `jdbc:h2:./listinfo`) with a
  single `SCRAPE_DATA` table (one row per list: last month/message processed). This is what
  makes `IndexNew` incremental.
- `ConfigurationData` (in `model`) — builds the Meilisearch index settings: searchable/
  sortable/filterable attributes, stop words, and a large generated synonym set for IBM i
  platform terminology (e.g. "AS/400" ↔ "IBM i" ↔ "iSeries", "V5R4" ↔ "5.4", "S/36" naming
  variants). Extend synonym coverage here, not in indexing code.
- Messages matching `AbstractIndexer.EXCLUDE_SUBJECT_PATTERN` (admin notices, privacy
  statements, list guideline posts) are filtered out of both `IndexAll` and `IndexNew`.
