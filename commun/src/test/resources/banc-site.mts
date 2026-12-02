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
const app = express();
app.use("/site/app", createAppRouter({
  roles, trustedProxies: ["127.0.0.1"], devices: registry, ha, host: "igor.banc", log: () => {},
  askFromDevice: async (_owner: string, _id: string, _role: unknown, text: string) => ({ answer: `Reçu : ${text}`, actions: [{ kind: "light", label: "Salon allumé" }] }),
  dashboards: async () => new Map([["igor-admin", board]]),
  icon: (name: string) => (name === "mdi:lamp" ? "M0 0L1 1Z" : undefined),
  transcribe: async (audio: Buffer, mime: string) => `entendu ${audio.length} octets ${mime}`,
  events,
}));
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
