class Solution:
    def relativeSortArray(self, arr1: List[int], arr2: List[int]) -> List[int]:
        dic1  = {}
        dic2 = {}
        fin = []
        not2 = []
        for i in range(len(arr1)):
            if arr1[i] not in dic1:
                dic1[arr1[i]] = 1
            else:
                dic1[arr1[i]] += 1
        for i in range(len(arr2)):
            if arr2[i] not in dic2:
                dic2[arr2[i]] = 1
            else:
                dic2[arr2[i]] += 1
        for key in dic1:
            if key not in dic2:
                not2 = not2 + [key]*dic1[key]
        for num in arr2:
            fin = fin + [num]*dic1[num]
        s_not2 = sorted(not2)
        return(fin+s_not2)
            
        
        