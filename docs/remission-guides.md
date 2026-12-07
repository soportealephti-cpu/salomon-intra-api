# Guías de remisión internas

Módulo para RECEPCION, ADMIN y SA. Numeración independiente en la base de datos salomon_intra. Migración Flyway V34. No emite una GRE autorizada por SUNAT.

Variables opcionales del contenedor API:

- GUIDE_COMPANY_NAME (por defecto SALOMON Group & Asociados SAC)
- GUIDE_COMPANY_RUC (11 dígitos)
- GUIDE_COMPANY_MTC
- GUIDE_COMPANY_ADDRESS
- GUIDE_COMPANY_PHONE
- GUIDE_COMPANY_EMAIL

El frontend consulta estos datos al abrir el formulario. El PDF usa la configuración vigente al descargarlo. No copiar identificadores de otra empresa. Si no se configuran RUC o MTC, se muestran como no configurados. Reiniciar la API tras cambiar las variables.

Ejecutar mvn clean verify antes del despliegue. Desplegar primero backend (incluida migración), después frontend.
