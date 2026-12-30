class Solution:
    def groupAnagrams(self, strs: List[str]) -> List[List[str]]:
        s_strs = []
        dic = {}
        fin = []
        for strx in strs:
            s_strs.append(''.join(sorted(strx)))
        #print(s_strs)
        for i in range(len(strs)):
            if s_strs[i] not in dic:
                dic[s_strs[i]] = [strs[i]]
            else:
                dic[s_strs[i]].append(strs[i])
        for key in dic:
            fin.append(dic[key])
        return fin