-- Application tables (ADR-004 section 4). Timestamps are ISO-8601 UTC text, enums are stored as codes.
CREATE TABLE cases (
  id                       INTEGER PRIMARY KEY AUTOINCREMENT,
  status                   TEXT NOT NULL,
  case_type                TEXT NOT NULL,
  reason_category          TEXT NOT NULL,
  form_json                TEXT NOT NULL,
  order_verification       TEXT NOT NULL,
  order_number_entered     TEXT,
  order_id                 INTEGER REFERENCES orders(id),
  order_item_id            INTEGER REFERENCES order_items(id),
  customer_id              INTEGER REFERENCES customers(id),
  product_id               INTEGER REFERENCES products(id),
  differences_json         TEXT NOT NULL DEFAULT '[]',
  purchase_date_effective  TEXT NOT NULL,
  business_date            TEXT NOT NULL,
  image_description_json   TEXT,
  rules_json               TEXT,
  judgments_json           TEXT,
  applied_thresholds_json  TEXT,
  proposal_json            TEXT,
  proposed_decision        TEXT,
  next_step                TEXT,
  agent_output_json        TEXT,
  injection_detected       INTEGER NOT NULL DEFAULT 0,
  failed_stage             TEXT,
  final_decision           TEXT,
  decision_source          TEXT,
  justification            TEXT,
  differs_from_proposal    INTEGER,
  decided_at               TEXT,
  created_at               TEXT NOT NULL,
  updated_at               TEXT NOT NULL
);

CREATE INDEX idx_cases_customer_id ON cases(customer_id);
CREATE INDEX idx_cases_decided_at ON cases(decided_at);
CREATE INDEX idx_cases_status ON cases(status);

CREATE TABLE case_images (
  case_id          INTEGER PRIMARY KEY REFERENCES cases(id),
  jpeg             BLOB NOT NULL,
  width            INTEGER NOT NULL,
  height           INTEGER NOT NULL,
  original_format  TEXT NOT NULL,
  original_bytes   INTEGER NOT NULL,
  created_at       TEXT NOT NULL
);

CREATE TABLE stage_runs (
  id                 INTEGER PRIMARY KEY AUTOINCREMENT,
  case_id            INTEGER NOT NULL REFERENCES cases(id),
  stage              TEXT NOT NULL,
  attempt            INTEGER NOT NULL,
  status             TEXT NOT NULL,
  started_at         TEXT NOT NULL,
  finished_at        TEXT,
  model_id           TEXT,
  latency_ms         INTEGER,
  http_status        INTEGER,
  error_code         TEXT,
  error_message      TEXT,
  input_tokens       INTEGER,
  output_tokens      INTEGER,
  cost_usd           REAL,
  raw_response_json  TEXT
);

CREATE INDEX idx_stage_runs_case_stage_attempt ON stage_runs(case_id, stage, attempt);

CREATE TABLE case_messages (
  id               INTEGER PRIMARY KEY AUTOINCREMENT,
  case_id          INTEGER NOT NULL REFERENCES cases(id),
  seq              INTEGER NOT NULL,
  role             TEXT NOT NULL,
  kind             TEXT NOT NULL,
  content          TEXT NOT NULL,
  status           TEXT NOT NULL,
  tool_calls_json  TEXT,
  first_token_ms   INTEGER,
  created_at       TEXT NOT NULL
);

CREATE INDEX idx_case_messages_case_seq ON case_messages(case_id, seq);
