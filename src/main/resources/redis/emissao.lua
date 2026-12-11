-- KEYS[1]: chave do token (refresh:{hash})
-- KEYS[2]: chave da família (session:{session_id})
-- ARGV[1]: session_id, ARGV[2]: user_id, ARGV[3]: expires_at (ms)
-- ARGV[4]: ip_hash, ARGV[5]: user_agent

if redis.call('EXISTS', KEYS[1]) == 1 or redis.call('EXISTS', KEYS[2]) == 1 then
  return 'COLLISION'
end

local expires_at = tonumber(ARGV[3])

redis.call('HSET', KEYS[2],
  'user_id', ARGV[2],
  'status', 'active',
  'expires_at', ARGV[3])
redis.call('PEXPIREAT', KEYS[2], expires_at)

redis.call('HSET', KEYS[1],
  'session_id', ARGV[1],
  'user_id', ARGV[2],
  'status', 'active',
  'expires_at', ARGV[3],
  'ip_hash', ARGV[4],
  'user_agent', ARGV[5])
redis.call('PEXPIREAT', KEYS[1], expires_at)

return 'OK'