class Solution:
    def twosum(self,nu, target):
        dic = {}
        fin = []
        for nux in nu:
            if target-nux not in dic:
                dic[nux] = 0
            else:
                fin.append([min(nux,target-nux),max(nux,target-nux)])
        return fin
    def threeSum(self, nums: List[int]) -> List[List[int]]:
        fin = set()
        s_fin = {}
        if len(nums) < 3:
            return []
        if nums == [0]*len(nums):
            return [[nums[0]]*3]
        for i in range(len(nums)):
            twot = self.twosum(nums[0:i]+nums[i+1:],-nums[i])
            #print(twot)
            for two in twot:
                if nums[i] < two[0] :
                    gran = [nums[i]]+two
                    #print(nums[i],two,gran)
                    fin.add(tuple(gran))
                elif nums[i] > two[1]:
                    gran = two+[nums[i]]
                    #print(nums[i],two,gran)
                    fin.add(tuple(gran))
                else:
                    gran = [two[0],nums[i],two[1]]
                    #print(nums[i],two,gran)
                    fin.add(tuple(gran))
        fin = list(fin)
        #print(fin)
        ret = [list(v) for v in fin]
        return ret
        #promise = []
        #for ele in fin:
        #    if set(ele) not in s_fin:
        #        promise.append(ele)
        #        s_fin.append(set(ele))
        #return promise
            