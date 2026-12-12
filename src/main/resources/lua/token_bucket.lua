-- 报名令牌桶：按活动独立分桶，时间由应用侧传入，保证脚本确定性。
-- KEYS[1]: 桶 key
-- ARGV[1]: capacity
-- ARGV[2]: refillPerSecond
-- ARGV[3]: nowMillis
-- ARGV[4]: 本次消耗令牌数（固定 1）
-- 返回：1 放行 / 0 拒绝 / -1 参数非法
-- 时钟回拨（并发下应用传入时间乱序）不报错，按 lastTs 处理：不补充、不写回更小时间戳。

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

-- 并发下各线程取 System.currentTimeMillis() 的顺序可能与 Redis 执行顺序不一致。
-- 把时间钳到 lastTs：乱序请求这一次不补充令牌，但照常判断放行，避免误报 500。
local effectiveNow = now
if effectiveNow < lastTs then
    effectiveNow = lastTs
end

tokens = math.min(capacity, tokens + (effectiveNow - lastTs) / 1000 * refill)

local allowed = 0
if tokens >= requested then
    tokens = tokens - requested
    allowed = 1
end

redis.call('HSET', key, 'tokens', tokens, 'ts', effectiveNow)
local idleTtl = math.ceil(capacity / refill * 1000) + 1000
redis.call('PEXPIRE', key, idleTtl)

return allowed
