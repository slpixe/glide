package dev.glide;

final class Slots {
    static String letter(int index){
        StringBuilder s=new StringBuilder();
        do {
            s.append((char)('A'+index%26));
            index=index/26-1;
        }while(index>=0);
        return s.reverse().toString();
    }
    static int afterSwap(int current,int from,int to){
        return current==from?to:current==to?from:current;
    }
}
