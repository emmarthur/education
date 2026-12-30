class Solution:
    def numberOfPairs(self, nums: List[int]) -> List[int]:
        dic = {}
        for i in range(len(nums)):
            if nums[i] not in dic:
                dic[nums[i]] = 1
            else:
                 dic[nums[i]] += 1
        #print(dic)
        count = 0
        pairs = 0
        for key in dic:
            if dic[key]%2 != 0:
                count += 1
            pairs += (dic[key]//2)
        return [pairs,count]