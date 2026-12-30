class Solution:
    def twoOutOfThree(self, nums1: List[int], nums2: List[int], nums3: List[int]) -> List[int]:
        dic1 = {nums1[i]:-1 for i in range(len(nums1))}
        dic2 = {nums2[i]:-1 for i in range(len(nums2))}
        dic3 = {nums3[i]:-1 for i in range(len(nums3))}
        findic = {}
        for key in dic1:
            if key in dic2 or key in dic3:
                findic[key] = -1
        for key in dic2:
            if key in dic3:
                findic[key] = -1
        return findic.keys()
                