class Solution:
    def minimumAbsDifference(self, arr: List[int]) -> List[List[int]]:
        s_arr = sorted(arr)
        dic = {}
        
        for i in range(1,len(s_arr)):
            absy = abs(s_arr[i]-s_arr[i-1])
            if absy not in dic:
                dic[absy] = [[s_arr[i-1],s_arr[i]]]
            else:
                dic[absy].append([s_arr[i-1],s_arr[i]])
        #print(dic)
        miny = float("inf")
        for key in dic:
            if key < miny:
                miny = key
        return dic[miny]
            