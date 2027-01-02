package cn.ddlradar.app;

import java.util.List;

// Keep totals and ordering independent of the number of Android views on screen.
final class PageSlice<T> {
    static final int SIZE=30;
    final int index,pages;
    final List<T> items;
    PageSlice(List<T> all,int requested){
        pages=Math.max(1,(all.size()+SIZE-1)/SIZE);
        index=Math.max(0,Math.min(requested,pages-1));
        int first=index*SIZE;
        items=all.subList(first,Math.min(all.size(),first+SIZE));
    }
}
