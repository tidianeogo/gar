# --- construction (sur l'architecture de la machine de build : le résultat est indépendant du processeur)
FROM --platform=$BUILDPLATFORM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build --configuration production

# --- service statique (nginx) ; config.json est généré au démarrage depuis les variables d'environnement
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/frontend/browser /usr/share/nginx/html
COPY config.json.template /etc/seap/config.json.template
COPY docker-entrypoint.d/40-seap-config.sh /docker-entrypoint.d/40-seap-config.sh
RUN chmod +x /docker-entrypoint.d/40-seap-config.sh
ENV SEAP_API_URL=http://localhost:8080 SEAP_KEYCLOAK_URL=http://localhost:8180 SEAP_PLATFORM_REALM=seap-plateforme \
    SEAP_CLIENT_ID=seap-portail SEAP_ORGANISATION_DEFAUT=demo
EXPOSE 80
