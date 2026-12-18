FROM postgres:17
COPY seed.sql /seed.sql
CMD ["psql", "-v", "ON_ERROR_STOP=1", "-h", "db", "-U", "paylink", "-d", "paylink", "-f", "/seed.sql"]
