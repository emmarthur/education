class Solution:
    def myAtoi(self, s: str) -> int:
        started  = False
        fin = ""
        neg = False
        dic = {"0":-1,"1":-1,"2":-1,"3":-1,"4":-1,"5":-1,"6":-1,"7":-1,"8":-1, "9":-1}
        sign = {"-":0,"+":0}
        if s == "":
            return 0
        if s[0] not in digits and s[0] != " " and s[0] not in sign:
            return 0    
        for i in range(len(s)):
            if not started and (s[i] in dic or s[i] in sign):
                fin += s[i]
                started = True
            elif not started and s[i] == " ":
                pass
            elif not started and s[i] != " " and s[i] not in sign:
                return  0
            elif started and s[i] in dic:
                fin += s[i]
            else:
                break
        if fin  == "":
            return 0
        #print(fin)
        if fin[0] == "-":
            neg = True
        else:
            neg = False
        count = 0
        inty = 0
        for i in range(len(fin)-1,0,-1):
            inty += int(fin[i])*(10**count)
            count += 1
        if fin[0] in dic:
            inty += int(fin[0])*(10**count)
        if neg:
            inty = -1*inty
        if inty < (-2**31):
            return -2**31
        elif inty > (2**31)-1:
            return (2**31)-1
        else:
            return inty
                
        