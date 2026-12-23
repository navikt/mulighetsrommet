import { KurstypeKode, OpplaringKategoriseringDetaljer } from "@tiltaksadministrasjon/api-client";
import { expect, test } from "vitest";
import { medNorskprove, toOpplaringKategoriseringRequest } from "./mappers";

const opplaring: OpplaringKategoriseringDetaljer = {
  kurstype: null,
  bransje: null,
  forerkort: [],
  innholdElementer: [],
  sertifiseringer: [],
  norskprove: false,
  utdanningslop: null,
};

test("beholder utdanningsprogram og lærefag uten kurstype", () => {
  const program = { id: "1390a963-e9b2-4677-bb87-243f4638b7a1", navn: "Bygg- og anleggsteknikk" };
  const fag = { id: "c8ac69fa-6ba6-494f-95e1-6ec9be06086d", navn: "Fjell- og bergverksfaget" };

  const request = toOpplaringKategoriseringRequest({
    ...opplaring,
    utdanningslop: { utdanningsprogram: program, utdanninger: [fag] },
  });

  expect(request).toEqual({
    kurstype: null,
    bransje: null,
    forerkort: null,
    innholdElementer: null,
    sertifiseringer: null,
    norskprove: null,
    utdanningslop: { utdanningsprogram: program.id, utdanninger: [fag.id] },
  });
});

test.each([
  [null, false],
  [false, false],
  [true, true],
] as const)("norskopplæring med norskprøve %s sendes som %s", (norskprove, forventet) => {
  const request = toOpplaringKategoriseringRequest({
    ...opplaring,
    norskprove,
    kurstype: {
      id: "01935284-4f57-730a-8bd8-4cb07d43e5cf",
      kode: KurstypeKode.NORSKOPPLAERING,
      navn: "Norskopplæring",
    },
  });

  expect(request).toEqual({
    kurstype: KurstypeKode.NORSKOPPLAERING,
    bransje: null,
    forerkort: null,
    innholdElementer: [],
    sertifiseringer: null,
    norskprove: forventet,
    utdanningslop: null,
  });
});

test("fjerner norskprøve når kurstypen endres fra norskopplæring", () => {
  const request = medNorskprove({
    kurstype: KurstypeKode.GRUNNLEGGENDE_FERDIGHETER,
    bransje: null,
    forerkort: null,
    innholdElementer: [],
    sertifiseringer: null,
    norskprove: true,
    utdanningslop: null,
  });
  expect(request?.norskprove).toBeNull();
});
