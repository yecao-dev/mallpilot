-- Write a store's latest queue report into Redis, but only if it is newer than what is there.
-- "Newer" means a later reportedAt, or the same reportedAt with a larger reportId (tie-break).
-- This keeps two workers that finish out of order from overwriting a new value with an old one,
-- and makes processing the same event twice a no-op (returns 0).
--
-- KEYS[1] = queue:latest:{storeId}
-- ARGV    = reportedAtMs, reportId, waitMin, isDemo, expireAtMs (reportedAt + 30 min)
local curAt = tonumber(redis.call('HGET', KEYS[1], 'reportedAt') or '-1')
local curId = tonumber(redis.call('HGET', KEYS[1], 'reportId') or '-1')
local at, id = tonumber(ARGV[1]), tonumber(ARGV[2])
if at > curAt or (at == curAt and id > curId) then
  redis.call('HSET', KEYS[1], 'reportedAt', ARGV[1], 'reportId', ARGV[2],
             'waitMin', ARGV[3], 'isDemo', ARGV[4])
  redis.call('PEXPIREAT', KEYS[1], ARGV[5])
  return 1
end
return 0
