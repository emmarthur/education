class Solution:
    def findDifference(self, nums1: List[int], nums2: List[int]) -> List[List[int]]:
        set1 = set(nums1)
        set2 = set(nums2)
        #print(set1,set2)
        diff1 = set1-set2
        diff2 = set2-set1
        return([[num1 for num1 in diff1],[num2 for num2 in diff2]])