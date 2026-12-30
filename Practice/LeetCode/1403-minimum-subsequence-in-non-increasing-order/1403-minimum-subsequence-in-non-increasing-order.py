class Solution:
    def minSubsequence(self, nums: List[int]) -> List[int]:
        indices = [(nums[i],i) for i in range(len(nums))]
        #s_ind = sorted(indices,lambda a: a[0])
        part = []
        if len(nums) == 1:
            return nums
        s_nums = sorted(nums)
        #print(s_nums)
        i = len(s_nums)-1
        while sum(s_nums[i:]) <= sum(s_nums[:i]):
            #print(i)
            i-=1
        return sorted(s_nums[i:],reverse = True)
                
            