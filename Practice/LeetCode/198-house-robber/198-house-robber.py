class Solution:
    def rob(self, nums: List[int]) -> int:
        n = len(nums)
        if len(nums) == 1:
            return nums[0]
        elif len(nums) == 2:
            return max(nums)
        else:
            DP = [0]*n
            DP[0] = nums[0]
            DP[1] = max(nums[0],nums[1])
            for i in range(2,len(nums)):
                DP[i] = max(nums[i]+DP[i-2],DP[i-1])
            return DP[-1]