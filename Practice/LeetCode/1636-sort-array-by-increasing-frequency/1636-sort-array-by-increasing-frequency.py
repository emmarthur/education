class Solution:
    def frequencySort(self, nums: List[int]) -> List[int]:
        dic = {}
        fin = []
        for num in nums:
            if num not in dic:
                dic[num] = 1
            else:
                dic[num] += 1
        lisy = dic.keys()
        s_lisy = sorted(lisy,key = lambda a: (dic[a],-a))
        for num in s_lisy:
            fin = fin + [num]*dic[num]
        return fin