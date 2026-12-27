-- Programs: weeks of days, each day one of the templates. One program is the current one, and it
-- remembers which day comes next; finishing that day's workout on the phone moves it on.

CREATE TABLE programs (
  id INTEGER PRIMARY KEY,
  name TEXT NOT NULL,
  notes TEXT NOT NULL DEFAULT '',
  weeks TEXT NOT NULL DEFAULT '[]',   -- JSON: [{days: [{key, templateId}]}]; key is unique within the program
  created_at INTEGER NOT NULL,
  is_current INTEGER NOT NULL DEFAULT 0,
  next_day_key INTEGER                -- the key of the day that's up next; NULL = the first day
);
