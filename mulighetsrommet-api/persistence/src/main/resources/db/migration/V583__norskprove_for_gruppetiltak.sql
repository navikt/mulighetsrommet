update opplaring_kategorisering ok
set norskprove = false
from opplaring_kategorisering_kurstype okk
where okk.id = ok.kurstype_id
  and okk.kode = 'NORSKOPPLAERING'
  and ok.norskprove is null
  and not exists (select 1
                  from gjennomforing g
                  where g.id = ok.id
                    and g.gjennomforing_type = 'ENKELTPLASS');
