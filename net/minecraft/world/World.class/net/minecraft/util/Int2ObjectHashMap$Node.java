package net.minecraft.util;

class Int2ObjectHashMap$Node {
    final int key;
    Object value;
    Int2ObjectHashMap$Node next;
    final int hash;

    Int2ObjectHashMap$Node(int hash, int key, Object value, Int2ObjectHashMap$Node next) {
        this.value = value;
        this.next = next;
        this.key = key;
        this.hash = hash;
    }

    public final int getKey() {
        return this.key;
    }

    public final Object getValue() {
        return this.value;
    }

    @Override
    public final boolean equals(Object object) {
        if (!(object instanceof Int2ObjectHashMap$Node)) {
            return false;
        } else {
            Int2ObjectHashMap$Node var2 = (Int2ObjectHashMap$Node) object;
            Integer var3 = this.getKey();
            Integer var4 = var2.getKey();
            if (var3 == var4 || var3 != null && var3.equals(var4)) {
                Object var5 = this.getValue();
                Object var6 = var2.getValue();
                if (var5 == var6 || var5 != null && var5.equals(var6)) {
                    return true;
                }
            }

            return false;
        }
    }

    @Override
    public final int hashCode() {
        return Int2ObjectHashMap.syntheticGetHash(this.key);
    }

    @Override
    public final String toString() {
        return this.getKey() + "=" + this.getValue();
    }
}
