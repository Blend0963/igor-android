// Banc d'essai : le VRAI routeur des applications du site d'Igor (server/src/site/app-router.ts),
// avec un registre en mémoire et un Home Assistant simulé. Lancé par SiteCrossTest.
// Écrit sur la sortie une ligne JSON : { port, code, host }. Confirme tout appareil en attente,
// comme le ferait le propriétaire sur la page « Appareils ».
import type { AddressInfo } from "node:net";
import { createRequire } from "node:module";

const server = process.env.IGOR_SERVER_DIR!;
// Express comes from the site's own folder: this file lives in another repository.
const express = createRequire(`${server}/package.json`)("express");
const { createAppRouter } = await import(`${server}/src/site/app-router.ts`);
const { DeviceRegistry } = await import(`${server}/src/site/devices.ts`);
const { parseRoles } = await import(`${server}/src/site/roles.ts`);

const roles = parseRoles({
  roles: [{
    name: "telephone", device: true, disarm: true, talk: true,
    read: ["light.*", "sensor.*"], except: ["input_boolean.etat_de_l_alarme"],
    call: [{ services: ["light.*"], entities: ["light.*"] }],
  }],
});
const registry = new DeviceRegistry({ startedAt: Date.now() - 3_600_000, isDeviceRole: (r: string) => r === "telephone" });
const calls: string[] = [];
const ha = {
  states: async () => [
    { entity_id: "light.salon", state: "on", attributes: { friendly_name: "Salon" }, last_changed: "", last_updated: "" },
    { entity_id: "sensor.dedans", state: "21.4", attributes: { unit_of_measurement: "°C" }, last_changed: "", last_updated: "" },
    { entity_id: "lock.porte", state: "locked", attributes: {}, last_changed: "", last_updated: "" },
  ],
  call: async (domain: string, service: string, entities: string[], data: Record<string, unknown>) => {
    calls.push(`${domain}.${service} ${entities.join(",")}`);
    if (domain === "nives" && service === "disarm") return { ok: data.code === "4321" };
    return undefined;
  },
};
const app = express();
app.use("/site/app", createAppRouter({
  roles, trustedProxies: ["127.0.0.1"], devices: registry, ha, host: "igor.banc", log: () => {},
  askFromDevice: async (_owner: string, _id: string, _role: unknown, text: string) => ({ answer: `Reçu : ${text}`, actions: [{ kind: "light", label: "Salon allumé" }] }),
}));
app.get("/banc/calls", (_req, res) => { res.json(calls); });
const listener = app.listen(0, "127.0.0.1", () => {
  const { code } = registry.createCode("telephone", "Téléphone du banc");
  setInterval(() => { for (const d of registry.list()) if (d.state === "pending") registry.confirm(d.id, "proprietaire"); }, 50);
  console.log(JSON.stringify({ port: (listener.address() as AddressInfo).port, code, host: "igor.banc" }));
});
