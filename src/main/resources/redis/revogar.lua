-- KEYS[1]: chave do token (refresh:{hash})
-- KEYS[2]: chave da família (session:{session_id})
-- ARGV[1]: session_id

if redis.call('HGET', KEYS[1], 'session_id') ~= ARGV[1] then
  return 0
end

if redis.call('HGET', KEYS[2], 'status') == 'active' then
  redis.call('HSET', KEYS[2], 'status', 'revoked')
end

return 1