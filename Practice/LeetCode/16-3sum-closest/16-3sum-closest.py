class Solution:
    def threeSumClosest(self, nums: List[int], target: int) -> int:
        mini = float("inf")
        nums = sorted(nums)
        for i in range(len(nums)-2):
            k = len(nums)-1
            j = i+1
            while j < k:
                res = nums[i]+nums[j]+nums[k] - target
                if abs(mini) > abs(res):
                    mini = res
                if res == 0:
                    return target
                elif res > 0:
                    k -= 1 
                else:
                    j+=1
        return mini + target