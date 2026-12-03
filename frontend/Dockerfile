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
COPY config.json.template /etc/gar/config.json.template
COPY docker-entrypoint.d/40-gar-config.sh /docker-entrypoint.d/40-gar-config.sh
RUN chmod +x /docker-entrypoint.d/40-gar-config.sh
ENV GAR_API_URL=http://localhost:8080 GAR_KEYCLOAK_URL=http://localhost:8180 GAR_PLATFORM_REALM=gar-plateforme \
    GAR_CLIENT_ID=gar-portail GAR_ORGANISATION_DEFAUT=demo
EXPOSE 80
