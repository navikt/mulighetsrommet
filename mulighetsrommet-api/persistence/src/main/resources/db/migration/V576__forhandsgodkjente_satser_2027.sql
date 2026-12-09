update prismodell
set satser = satser || '[
  {
    "gjelderFra": "2027-01-01",
    "sats": {
      "belop": 22535,
      "valuta": "NOK"
    }
  }
]'::jsonb
where system_id = 'ARBEIDSFORBEREDENDE_TRENING';

update prismodell
set satser = satser || '[
  {
    "gjelderFra": "2027-01-01",
    "sats": {
      "belop": 18101,
      "valuta": "NOK"
    }
  }
]'::jsonb
where system_id = 'VARIG_TILRETTELAGT_ARBEID_SKJERMET';

update prismodell
set satser = satser || '[
  {
    "gjelderFra": "2027-01-01",
    "sats": {
      "belop": 7592,
      "valuta": "NOK"
    }
  }
]'::jsonb
where system_id = 'TILRETTELAGT_ARBEID_ORDINAER';
