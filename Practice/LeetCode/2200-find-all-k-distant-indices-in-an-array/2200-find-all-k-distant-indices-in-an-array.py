class Solution:
    def findKDistantIndices(self, nums: List[int], key: int, k: int) -> List[int]:
        fin = set()
        for i in range(len(nums)):
                for j in range(len(nums)):
                    if abs(j-i) <= k and nums[j] == key:
                        fin.add(i)
                        break
        return list(fin)

        