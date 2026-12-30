class Solution:
    def minStartValue(self, nums: List[int]) -> int:
        sums = []
        total = 0
        for i in range(len(nums)):
            total += nums[i]
            sums.append(total)
        miny = min(sums)
        if miny > 0:
            return 1
        else:
            return (1-miny)