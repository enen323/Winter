-- 聚合最近 N 个桶取 Top-N，并清理窗口外桶与临时榜单 key。
-- KEYS[1..(N)]: 最近 N 个桶 key（含不存在的桶，视为空）
-- KEYS[N+1]: 临时榜单 key
-- ARGV[1]: topN
-- ARGV[2..]: 窗口外待删除的桶 key
-- 返回 (activityId, score) 交替数组；参数非法返回单元素 [-1]。

local resultKey = KEYS[#KEYS]
local bucketCount = #KEYS - 1
local topN = tonumber(ARGV[1])

if not resultKey or resultKey == '' or bucketCount < 1
   or not topN or topN < 1 or topN ~= math.ceil(topN) then
    return {-1}
end

-- ZUNIONSTORE destination numkeys key [key ...]；默认聚合方式即 SUM。
-- unpack 必须是 redis.call 的最后一个实参，否则 Redis Lua 沙箱只展开首值并报语法错误。
redis.call('ZUNIONSTORE', resultKey, bucketCount, unpack(KEYS, 1, bucketCount))
local top = redis.call('ZREVRANGE', resultKey, 0, topN - 1, 'WITHSCORES')

-- 删除窗口外桶（DEL 不存在的 key 无害，故无需先判断）
for i = 2, #ARGV do
    redis.call('DEL', ARGV[i])
end
redis.call('DEL', resultKey)

return top
