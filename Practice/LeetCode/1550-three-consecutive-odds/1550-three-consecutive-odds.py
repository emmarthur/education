class Solution:
    def threeConsecutiveOdds(self, arr: List[int]) -> bool:
        if len(arr) < 3:
            return False
        for i in range(len(arr)-2):
            count = 0
            for j in range(i,i+3):
                if arr[j]%2 != 0:
                    count += 1
            if count == 3:
                return True
        return False