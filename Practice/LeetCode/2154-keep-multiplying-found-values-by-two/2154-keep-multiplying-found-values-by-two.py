class Solution:
    def findFinalValue(self, nums: List[int], original: int) -> int:
        dic = {nums[i]:-1 for i in range(len(nums))}
        while original in dic:
            original*= 2
        return original