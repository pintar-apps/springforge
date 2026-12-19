package com.pintarapps.springforge.auth._interface;

@FunctionalInterface
public interface ICheckedSupplier<T> {
    T get() throws Exception;
}
