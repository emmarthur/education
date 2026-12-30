class Solution:
    def sortArrayByParityII(self, nums: List[int]) -> List[int]:
        fin = [-1]*len(nums)
        even = sorted([nums[i] for i in range(len(nums)) if nums[i]%2 == 0])
        odd = sorted([nums[i] for i in range(len(nums)) if nums[i]%2 != 0])
        i = 0
        j = 0
        k = 0
        for k in range(len(nums)):
            if k%2 == 0:
                fin[k] = even[i]
                i+=1
            else:
                fin[k] = odd[j]
                j+=1
        return fin
                