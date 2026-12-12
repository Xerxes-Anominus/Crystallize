package crystallize.ai.stealth;

import java.util.Arrays;

final class NodeHeap {

    private int[] nodes = new int[1024];
    private float[] keys = new float[1024];
    private int size;

    boolean isEmpty() {
        return size == 0;
    }

    void clear() {
        size = 0;
    }

    void push(int node, float key) {
        if(size == nodes.length) {
            nodes = Arrays.copyOf(nodes, size * 2);
            keys = Arrays.copyOf(keys, size * 2);
        }

        int i = size++;

        while(i > 0) {
            int parent = (i - 1) >> 1;
            if(keys[parent] <= key) break;
            nodes[i] = nodes[parent];
            keys[i] = keys[parent];
            i = parent;
        }

        nodes[i] = node;
        keys[i] = key;
    }
    
    int pop() {
        int top = nodes[0];
        size--;

        if(size > 0) {
            int node = nodes[size];
            float key = keys[size];
            int i = 0;

            while(true) {
                int child = 2 * i + 1;
                if(child >= size) break;
                if(child + 1 < size && keys[child + 1] < keys[child]) child++;
                if(keys[child] >= key) break;
                nodes[i] = nodes[child];
                keys[i] = keys[child];
                i = child;
            }

            nodes[i] = node;
            keys[i] = key;
        }

        return top;
    }
}