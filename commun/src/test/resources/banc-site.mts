// Banc d'essai : le VRAI routeur des applications du site d'Igor (server/src/site/app-router.ts),
// avec un registre en mémoire, un Home Assistant simulé et un tableau de forme igor-wall.
// Lancé par SiteCrossTest. Écrit sur la sortie une ligne JSON : { port, code, codeTablette, host }.
// Confirme tout appareil en attente, comme le ferait le propriétaire sur la page « Appareils ».
import type { AddressInfo } from "node:net";
import { createRequire } from "node:module";

const server = process.env.IGOR_SERVER_DIR!;
// Express comes from the site's own folder: this file lives in another repository.
const express = createRequire(`${server}/package.json`)("express");
const { createAppRouter } = await import(`${server}/src/site/app-router.ts`);
const { DeviceRegistry } = await import(`${server}/src/site/devices.ts`);
const { parseRoles } = await import(`${server}/src/site/roles.ts`);
const { createMajIgor } = await import(`${server}/src/site/maj-igor.ts`);
const { createMajMaison } = await import(`${server}/src/site/maj-maison.ts`);
const { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } = await import("node:fs");
const { tmpdir } = await import("node:os");
const { join } = await import("node:path");

const roles = parseRoles({
  roles: [
    {
      name: "telephone", device: true, disarm: true, talk: true, admin: true,
      read: ["light.*", "sensor.*"], except: ["input_boolean.etat_de_l_alarme"],
      call: [{ services: ["light.*"], entities: ["light.*"] }],
      dashboards: ["igor-admin"], home: "/igor-admin",
    },
    { name: "tablette", device: true, views: ["commandes"], dashboards: ["igor-admin"] },
  ],
});
const board = {
  title: "Admin",
  views: [
    { path: "commandes", title: "Commandes", type: "custom:igor-wall", cards: [
      { type: "custom:igor-tiles-card", icon: "mdi:lamp", tiles: [{ entity: "light.salon", name: "Salon", icon: "mdi:lamp" }] },
    ] },
    { path: "capteurs", title: "Capteurs", cards: [{ type: "entities", entities: ["sensor.dedans", "light.bureau"] }] },
  ],
};
const registry = new DeviceRegistry({ startedAt: Date.now() - 3_600_000, isDeviceRole: (r: string) => r === "telephone" || r === "tablette" });
const calls: string[] = [];
const ha = {
  states: async () => [
    { entity_id: "light.salon", state: "on", attributes: { friendly_name: "Salon" }, last_changed: "", last_updated: "" },
    { entity_id: "sensor.dedans", state: "21.4", attributes: { unit_of_measurement: "°C" }, last_changed: "", last_updated: "" },
    { entity_id: "light.bureau", state: "off", attributes: {}, last_changed: "", last_updated: "" },
    { entity_id: "lock.porte", state: "locked", attributes: {}, last_changed: "", last_updated: "" },
    // Une mise à jour de Home Assistant : hors de ce que le rôle lit, vue seulement par /maj.
    { entity_id: "update.un_module", state: "on", last_changed: "", last_updated: "",
      attributes: { installed_version: "1.0.0", latest_version: "1.1.0", in_progress: false, supported_features: 1 | 8 | 16, friendly_name: "Un module" } },
  ],
  call: async (domain: string, service: string, entities: string[], data: Record<string, unknown>) => {
    calls.push(`${domain}.${service} ${entities.join(",")}`);
    if (domain === "nives" && service === "disarm") return { ok: data.code === "4321" };
    return undefined;
  },
};
type Listener = (s: { entity_id: string; state: string; attributes: Record<string, unknown> }) => void;
const listeners = new Set<[Listener, (() => void) | undefined]>();
const events = {
  subscribe(l: Listener, reconnected?: () => void) {
    const entry: [Listener, (() => void) | undefined] = [l, reconnected];
    listeners.add(entry);
    return () => listeners.delete(entry);
  },
};
// Les mises à jour : un FAUX dossier partagé (rien n'est installé : la demande y est seulement déposée), une version
// « disponible » inventée, et le Home Assistant simulé.
const dossierMaj = mkdtempSync(join(tmpdir(), "banc-maj-"));
mkdirSync(join(dossierMaj, "demande"));
mkdirSync(join(dossierMaj, "etat"));
writeFileSync(join(dossierMaj, "etat", "etat.json"), JSON.stringify({
  v: 1, generation: 1, installee: "0.66.1", id: "0123456789abcdef", phase: "repos", code: "ok", de: "0.66.0", vers: "0.66.1", depuis: 1_764_990_000, retour: "aucun",
}));
process.on("exit", () => { rmSync(dossierMaj, { recursive: true, force: true }); });
for (const signal of ["SIGTERM", "SIGINT"] as const) process.on(signal, () => process.exit(0));
const maj = {
  igor: createMajIgor({ dossier: dossierMaj, installee: "0.66.1", generation: 1, versionDeMaster: async () => "0.67.0", infraDeMaster: async () => 1, quiALance: () => undefined }),
  maison: createMajMaison({ ha, pause: async () => {}, ask: async () => ["# Notes\n\ntexte"] }),
  application: async () => null,
};
const app = express();
app.use("/site/app", createAppRouter({
  roles, trustedProxies: ["127.0.0.1"], devices: registry, ha, host: "igor.banc", log: () => {},
  askFromDevice: async (_owner: string, _id: string, _role: unknown, text: string) => ({ answer: `Reçu : ${text}`, actions: [{ kind: "light", label: "Salon allumé" }] }),
  dashboards: async () => new Map([["igor-admin", board]]),
  icon: (name: string) => (name === "mdi:lamp" ? "M0 0L1 1Z" : undefined),
  transcribe: async (audio: Buffer, mime: string) => `entendu ${audio.length} octets ${mime}`,
  events, maj,
}));
// La demande déposée pour le service de la machine (vide : rien n'a été demandé).
app.get("/banc/demande", (_req, res) => {
  let texte = "";
  try { texte = readFileSync(join(dossierMaj, "demande", "demande"), "utf8"); } catch { /* pas de demande */ }
  res.json({ demande: texte });
});
app.get("/banc/calls", (_req, res) => { res.json(calls); });
// Pushes a change (the salon, then the bureau, which the tablet does not show), then Home Assistant « coming back ».
app.get("/banc/emit", (_req, res) => {
  for (const [l, r] of listeners) {
    l({ entity_id: "light.bureau", state: "on", attributes: {} });
    l({ entity_id: "light.salon", state: "off", attributes: { friendly_name: "Salon" } });
    r?.();
  }
  res.json({ listeners: listeners.size });
});
const listener = app.listen(0, "127.0.0.1", () => {
  const { code } = registry.createCode("telephone", "Téléphone du banc");
  const { code: codeTablette } = registry.createCode("tablette", "Tablette du banc");
  setInterval(() => { for (const d of registry.list()) if (d.state === "pending") registry.confirm(d.id, "proprietaire"); }, 50);
  console.log(JSON.stringify({ port: (listener.address() as AddressInfo).port, code, codeTablette, host: "igor.banc" }));
});
