-- 按桶累加本轮本地计数。
-- KEYS[1]: 当前桶 key
-- ARGV[1]: 桶兜底 TTL（秒）
-- ARGV[2..]: 成对的 (activityId, count)
-- 返回写入的 pair 数；参数非法返回 -1。

local key = KEYS[1]
local ttl = tonumber(ARGV[1])

if not key or key == '' or not ttl or ttl <= 0 or ttl ~= math.ceil(ttl) then
    return -1
end

local argc = #ARGV
if argc < 3 or (argc - 1) % 2 ~= 0 then
    return -1
end

local pairs = (argc - 1) / 2
for i = 2, argc, 2 do
    local aid = ARGV[i]
    local count = tonumber(ARGV[i + 1])
    if not aid or aid == '' or not count or count <= 0 or count ~= math.ceil(count) then
        return -1
    end
end

for i = 2, argc, 2 do
    redis.call('ZINCRBY', key, ARGV[i + 1], ARGV[i])
end
redis.call('EXPIRE', key, ttl)

return pairs
