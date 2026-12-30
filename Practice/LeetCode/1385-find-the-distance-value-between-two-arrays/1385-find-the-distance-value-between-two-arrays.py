class Solution:
    def findTheDistanceValue(self, arr1: List[int], arr2: List[int], d: int) -> int:
        count = 0
        for i in range(len(arr1)):
            dis = False
            for j in range(len(arr2)):
                if abs(arr1[i]-arr2[j])<= d:
                    dis = True
            if not dis:
                count += 1
        return count