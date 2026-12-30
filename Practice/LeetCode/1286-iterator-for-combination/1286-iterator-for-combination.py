class CombinationIterator:

    def __init__(self, characters: str, combinationLength: int):
        self.chars = characters
        self.clen = combinationLength
        self.vdic = {}
        for i in range(len(self.chars)):
            self.vdic[self.chars[i]] = i
        self.curr = ""
        self.end = -1
    def next(self) -> str:
        if self.curr == "":
            self.curr = self.chars[0:self.clen]
            return self.curr
        def nex(strand):
            #if type(strand) == int:
            #        print(self.curr, strand,self.clen)
            if len(strand) == 1:
                if strand == self.chars[-1]:
                    return strand
                else:
                    return self.chars[self.vdic[strand]+1]
            else:
                adv =  nex(strand[1:])
                print(adv,strand[1:])
                if adv == strand[1:]:
                    if self.chars[self.vdic[strand[0]]+1] != adv[0]: 
                        return self.chars[self.vdic[strand[0]]+1:self.vdic[strand[0]]+1+len(strand)]
                    else:
                        return strand[0]+adv               
                else:
                    #print(strand[0], adv)
                    return strand[0]+adv
        print(self.curr,"next")
        if len(nex(self.curr)) == len(self.curr):
            self.curr = nex(self.curr)
            return self.curr
        else:
            self.curr = self.chars[self.vdic[self.curr[0]]+1:self.vdic[self.curr[0]]+1+self.clen]
            return self.curr                
    def hasNext(self) -> bool:
        #print(self.curr,"hasnext")
        if self.curr == self.chars[(len(self.chars)-self.clen):]:
            return False
        else:
            return True


# Your CombinationIterator object will be instantiated and called as such:
# obj = CombinationIterator(characters, combinationLength)
# param_1 = obj.next()
# param_2 = obj.hasNext()