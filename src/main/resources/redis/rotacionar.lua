-- KEYS[1]: chave do token atual (refresh:{hash})
-- KEYS[2]: chave do novo token (refresh:{new_hash})
-- KEYS[3]: chave da família (session:{session_id})
-- ARGV[1]: session_id, ARGV[2]: now (ms), ARGV[3]: janela (ms), ARGV[4]: new_hash

local sid = ARGV[1]
local now = tonumber(ARGV[2])
local window = tonumber(ARGV[3])
local new_hash = ARGV[4]

if redis.call('HGET', KEYS[1], 'session_id') ~= sid then
  return {'INVALID'}
end

local fam = redis.call('HMGET', KEYS[3], 'status', 'user_id', 'expires_at')
if fam[1] ~= 'active' then
  return {'INVALID'}
end

local uid = fam[2]
local exp = fam[3]
local status = redis.call('HGET', KEYS[1], 'status')

if status == 'active' then
  local old = redis.call('HMGET', KEYS[1], 'ip_hash', 'user_agent')

  redis.call('HSET', KEYS[1],
    'status', 'rotated',
    'first_used_at', ARGV[2],
    'replaced_by', new_hash)

  redis.call('HSET', KEYS[2],
    'session_id', sid,
    'user_id', uid,
    'status', 'active',
    'expires_at', exp,
    'ip_hash', old[1],
    'user_agent', old[2])
  redis.call('PEXPIREAT', KEYS[2], tonumber(exp))

  return {'ROTATED', uid, exp}
end

if status == 'rotated' then
  local first = tonumber(redis.call('HGET', KEYS[1], 'first_used_at'))
  if first and now - first <= window then
    return {'INVALID'}
  end

  redis.call('HSET', KEYS[3], 'status', 'reused_detected')
  return {'REUSED', uid, sid}
end

return {'INVALID'}