class Solution:
    def maxAscendingSum(self, nums: List[int]) -> int:
        lengths = []
        for i in range(len(nums)):
            #print(i)
            total = nums[i]
            for j in range(i+1,len(nums)):
                if nums[j] > nums[j-1]:
                    total += nums[j]
                else:
                    break
            lengths.append(total)
        #print(lengths)
        return max(lengths)