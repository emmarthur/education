class Solution:
    def search(self, nums: List[int], target: int) -> int:
        def binsearch(left,right):
            if left > right:
                left = right
            if left == right:
                if nums[left] == target:
                    return left
                else:
                    return -1
            if right - left == 1:
                if nums[left] == target:
                    return left
                elif nums[right] == target:
                    return right
                else:
                    return -1
            mid = (left + right)//2
            #print(mid)
            if target == nums[mid]:
                return mid
            elif target < nums[mid]:
                if nums[mid] > nums[right] and target < nums[left]:
                    print("here1")
                    return binsearch(mid+1,right)
                #elif target <= nums[mid+1]
                else:
                    print("here2")
                    return binsearch(left,mid-1)
            else:
                if nums[mid] < nums[left] and target > nums[right]:
                    print("there1")
                    return binsearch(left,mid-1)
                else:
                    print("there2")
                    return binsearch(mid+1,right)
        return binsearch(0,len(nums)-1)
        
                    
                