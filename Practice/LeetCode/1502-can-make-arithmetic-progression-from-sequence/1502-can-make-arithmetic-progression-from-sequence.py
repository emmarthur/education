class Solution:
    def canMakeArithmeticProgression(self, arr: List[int]) -> bool:
        s_arr = sorted(arr)
        diff = s_arr[1]-s_arr[0]
        if len(arr) == 2:
            return True
        for i in range(2,len(s_arr)):
            if s_arr[i]-s_arr[i-1] != diff:
                return False
        return True