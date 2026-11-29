package com.pqrs.dominio;

/** Quién ejecuta una acción (se extrae de la sesión; nunca viene del cliente). */
public record Actor(Long id, String nombre, Rol rol, Long areaId) {}
