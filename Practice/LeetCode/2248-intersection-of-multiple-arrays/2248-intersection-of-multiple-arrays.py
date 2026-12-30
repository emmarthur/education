class Solution:
    def intersection(self, nums: List[List[int]]) -> List[int]:
        for i in range(len(nums)):
            nums[i] = {nums[i][j]:-1 for j in range(len(nums[i]))}
        fin = []
        for key in nums[0]:
            day = True
            for k in range(1,len(nums)):
                day = day and (key in nums[k])
            if day:
                fin.append(key)
        return sorted(fin)
                