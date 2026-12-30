class Solution:
    def coinChange(self, coins: List[int], amount: int) -> int:
        dp = [-1]*(amount+1)
        miny = min(coins)
        dp[0] = 0
        #if len(coins) == 1:
        #    if coins[0] < amount:
        #        return -1
        if amount == 0:
            return 0
        if amount < min(coins):
            return -1
        for oi in coins:
            if oi <= amount:
                dp[oi] = 1
        for i in range(1,amount+1):
            #print(dp)
            maxy = float("inf")
            for c in coins:
                if i-c >= 0 and dp[c] + dp[i-c] >= max(dp[c],dp[i-c]):
                    if dp[c] + dp[i-c] < maxy:
                        maxy = dp[c] + dp[i-c]
            if maxy == float("inf"):
                dp[i] = -1
            else:
                dp[i] = maxy
        #print(dp)
        return dp[-1]
                    
                    
                