class Solution:
    def canFormArray(self, arr: List[int], pieces: List[List[int]]) -> bool:
        arrio = {arr[i]:False for i in range(len(arr))}
        i = 0
        while i < len(arr):
            boo = False
            length = 0
            for j in range(len(pieces)):
                if pieces[j][0] == arr[i]:
                    if arr[i:i+len(pieces[j])] == pieces[j]:
                        boo = True
                        length = len(pieces[j])
            if boo == False:
                return False
            i+=length
        return True
                    
        #fin = True
        #for key in arr:
        #    fin = fin and key
        #return fin
                        
        