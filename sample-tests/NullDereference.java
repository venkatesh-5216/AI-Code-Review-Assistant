class NullDereference {
    String format() {
        Object value = null;
        return value.toString();
    }
}
