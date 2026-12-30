class Solution:
    def productExceptSelf(self, nums: List[int]) -> List[int]:
        left = [0]*len(nums)
        right = [0]*len(nums)
        fin = [0]*len(nums)
        left[0] = 1
        right[-1] = 1
        total = 1
        for i in range(1,len(nums)):
            total = total*nums[i-1]
            left[i] = total
        total = 1
        for j in range(len(nums)-2,-1,-1):
            total = total*nums[j+1]
            right[j] = total
        print(left)
        print(right)
        for k in range(len(nums)):
            fin[k] = left[k]*right[k]
        return fin
            
            