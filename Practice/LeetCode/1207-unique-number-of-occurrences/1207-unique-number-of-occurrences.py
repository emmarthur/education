class Solution:
    def uniqueOccurrences(self, arr: List[int]) -> bool:
        occur = {}
        numo = {}
        for i in range(len(arr)):
            if arr[i] not in occur:
                occur[arr[i]] = 1
            else:
                occur[arr[i]] += 1
        for key in occur:
            if occur[key] not in numo:
                numo[occur[key]] = 1
            else:
                numo[occur[key]] += 1
        for key in numo:
            if numo[key] >1:
                return False
        return True
        