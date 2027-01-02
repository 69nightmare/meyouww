-- Row level security on the last tables without it. Nobody outside could reach them (the schema is closed, and the
-- functions that use them work as their owner), so nothing changes for the app. With no policy, only those read them.
alter table private.whity enable row level security;
-- Already on in the live database, but not in these files.
alter table private.rate_limit_counters enable row level security;
