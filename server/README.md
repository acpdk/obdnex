# obdmain server

The app's only link to everyone else's: it receives anonymous reports, stores them, and sends back the knowledge learned from them. See `../SERVER_PLAN.md` for the design.

| Route | |
| --- | --- |
| `POST /v1/reports` | A batch of up to 50 reports, JSON, optionally gzip. Answers 202. Reports carrying anything like a VIN or impossible values are dropped; numbers are rounded to two decimals; only the month is stored. |
| `GET /v1/knowledge` | The latest published knowledge bundle, gzip JSON, with an `ETag`. 204 until one is published. |
| `GET /health` | For the container network only. |

```json
{
  "schema": 1,
  "reports": [
    {
      "id": "6f1c2a52-8a0e-4f3e-9d61-2b7a1f0c9e11",
      "kind": "scan",
      "vehicle": { "make": "Seat", "model": "Leon", "year": 2016, "fuel": "Diesel", "displacement": 2.0 },
      "body": { "codes": ["P0401"] }
    }
  ]
}
```

`kind` is `scan`, `test`, `case` or `type`. Every `vehicle` field is optional, except make and model for `type`.

| Kind | Body fields the server learns from |
| --- | --- |
| `scan` | `codes`: up to 64 distinct codes, `["P0171"]`. `readings`: `[{"sensor": "LONGFT1", "value": 11.5, "rpm": 800, "load": 20}]`, using the ids in `sensors.json`, rpm 0 to 10000 and load 0 to 100, up to 256. |

A report whose known fields do not fit is dropped.
| `case` | `codes`, `repair` (`component.action`) and `outcome`: `fixed`, `returned` or `unknown`. Only repairs whose component is approved count. |
| `type` | `prefix`: the first 8 characters of a VIN, which name the type of car and not the car. The bundle's `types` maps prefixes of 5 to 8 characters to a make and model once at least 10 reports agree and 80 % of them name the same model. |

## Learning

Once a day, and on start, one instance deletes reports older than 24 months and turns the rest into a knowledge candidate, saved only when it differs from the latest. A new candidate replaces the unpublished ones. Each row names its group: `level` is `all`, `fuel`, `make` or `model`, and `key` is `""`, the fuel, the make or `make/model`. The app uses the most specific group it finds. Nothing from fewer than 10 reports is included.

| Section | |
| --- | --- |
| `faults` | Share of scans with each code. |
| `baselines` | 5th, 50th and 95th percentile of each sensor in scans without codes, by thousand rpm (`rpm`) and quarter of load (`load`). |
| `pairs` | Codes seen together more often than by chance, with their `lift`. |
| `causes` | For each code, the probability that each repair is the fix and how often it holds (`success`). Each group is a Bayesian update of its parent (model → make → all, fuel → all), so a small group leans on the larger one. |

## Configuration

| Variable | Default | |
| --- | --- | --- |
| `DATABASE_URL` | required | Migrations in `migrations/` run on start. |
| `ADDR` | `0.0.0.0:8080` | |
| `CALLER_HEADER` | unset | `CF-Connecting-IP` behind Cloudflare. Addresses are only counted in memory, never stored. |
| `REQUESTS_PER_MINUTE` | 60 | Per address, or per /64 for IPv6. |
| `DEEPSEEK_API_KEY` | unset | Turns on the language model. Without it the server learns the same, unreviewed. |
| `LLM_MODEL` | `deepseek-flash` | `deepseek-v4-pro` costs about four times more. |
| `LLM_URL` | `https://api.deepseek.com` | Any OpenAI-compatible endpoint. |

## Develop

```bash
docker run -d --name obdmain-db -e POSTGRES_USER=obdmain -e POSTGRES_PASSWORD=dev -e POSTGRES_DB=obdmain -p 5432:5432 postgres:18
DATABASE_URL=postgres://obdmain:dev@localhost/obdmain cargo run
cargo test
```

## Deploy

1. In Cloudflare Zero Trust, create a tunnel and copy its token. Add a public hostname with path `^/v1/` pointing to `http://server:8080`.
2. In the zone's security settings, skip every bot challenge for paths starting with `/v1/`: the app cannot answer one. Add a cache rule that makes `/v1/knowledge` eligible for cache, so the edge serves it and respects its `Cache-Control`.
3. On the VPS, with only SSH open:

```bash
cp .env.example .env
sed -i "s/^POSTGRES_PASSWORD=$/POSTGRES_PASSWORD=$(openssl rand -hex 32)/" .env
docker compose up -d --build
```

No port is published; the tunnel dials out.

## Language model

It only helps the server; no user ever talks to it, and it only sees the fault catalogue and aggregates.

- **Ontology.** `obdmain-server ontology <faults.jsonl>` maps each catalogue cause to a repair id, `component.action` (such as `ignition_coil.replace`), and proposes the components. Answers are checked before they are kept, and a run picks up where the last one stopped.

  ```bash
  docker compose run --rm -v "$PWD/../app/src/main/assets/faults.jsonl:/faults.jsonl:ro" server ontology /faults.jsonl
  ```

  Proposals wait in `proposals` until a person approves them. Approved ones go into the bundle as `components` and `repairs`, the closed list the app asks "What fixed it?" with.

  ```bash
  docker compose exec db psql -U obdmain -c "UPDATE proposals SET state = 'approved' WHERE kind = 'component' AND subject = 'ignition_coil'"
  ```

- **Review.** Each new knowledge candidate is reviewed: flags for what looks implausible and mechanical hypotheses for the strongest findings, kept in `knowledge.metrics` for whoever publishes it.

## Publishing knowledge

The server writes candidates; publishing one is a deliberate step. The app gets the highest published version, so rolling back is rejecting the newest:

```bash
docker compose exec db psql -U obdmain -c "UPDATE knowledge SET state = 'published' WHERE version = 7"
docker compose exec db psql -U obdmain -c "UPDATE knowledge SET state = 'rejected' WHERE version = 7"
```
