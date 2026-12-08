-- 报名令牌桶：按活动独立分桶，时间由应用侧传入，保证脚本确定性。
-- KEYS[1]: 桶 key
-- ARGV[1]: capacity
-- ARGV[2]: refillPerSecond
-- ARGV[3]: nowMillis
-- ARGV[4]: 本次消耗令牌数（固定 1）
-- 返回：1 放行 / 0 拒绝 / -1 参数非法 / -2 时钟回拨

local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local refill = tonumber(ARGV[2])
local now = tonumber(ARGV[3])
local requested = tonumber(ARGV[4] or 1)

if not key or key == "" or not capacity or capacity < 1
   or not refill or refill <= 0 or not now or now < 0
   or not requested or requested < 1
   or capacity ~= math.ceil(capacity) or requested ~= math.ceil(requested) then
    return -1
end

local state = redis.call('HMGET', key, 'tokens', 'ts')
local tokens = tonumber(state[1])
local lastTs = tonumber(state[2])

if tokens == nil or lastTs == nil then
    tokens = capacity
    lastTs = now
end

if now < lastTs then
    return -2
end

tokens = math.min(capacity, tokens + (now - lastTs) / 1000 * refill)

local allowed = 0
if tokens >= requested then
    tokens = tokens - requested
    allowed = 1
end

redis.call('HSET', key, 'tokens', tokens, 'ts', now)
local idleTtl = math.ceil(capacity / refill * 1000) + 1000
redis.call('PEXPIRE', key, idleTtl)

return allowed
