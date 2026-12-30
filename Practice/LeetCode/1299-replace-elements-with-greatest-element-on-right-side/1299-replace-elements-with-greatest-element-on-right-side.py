class Solution:
    def replaceElements(self, arr: List[int]) -> List[int]:
        fin =  [max(arr[i+1:]) for i in range(len(arr)-1)]
        fin.append(-1)
        return fin