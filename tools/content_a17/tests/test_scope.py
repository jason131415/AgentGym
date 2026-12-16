import copy, importlib.util, json, unittest
from types import SimpleNamespace
from unittest.mock import patch
from pathlib import Path
R=Path(__file__).resolve().parents[3]
spec=importlib.util.spec_from_file_location('a17_pipeline',R/'tools/content_a17/pipeline.py');m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class A17ScopeTest(unittest.TestCase):
 @classmethod
 def setUpClass(cls):cls.p,_=m.build();cls.f=m.parent()
 def test_exact_reproducible_asset_and_complete_objects(self):
  self.assertEqual(m.encoded(self.p),m.encoded(m.build()[0]))
  self.assertEqual(m.encoded(self.p),(R/'app/src/androidTest/assets/p6-02g/a17-worked-parent.json').read_bytes())
  self.assertEqual(self.f['questions'],self.p['questions']);self.assertEqual(2223,sum(len(ca['blocks']) for k in m.kps(self.f) for ca in k['cards']))
  self.assertEqual(2227,sum(len(ca['blocks']) for k in m.kps(self.p) for ca in k['cards']))
  self.assertEqual('PASS',m.verify(self.p)['status'])
 def test_reading_formula_and_hypothetical_expected_json(self):
  blocks=m.target(self.p)['cards'][0]['blocks'];self.assertEqual((1467,14),m.units(blocks))
  self.assertEqual(dict(order_id='A17',category='delay',evidence_span='订单A17迟到'),json.loads(blocks[15]['code']))
  self.assertEqual(2,len(blocks[14]['items']));self.assertIn('教学假设',blocks[13]['text']);self.assertIn('不是某次模型调用',blocks[16]['text'])
  author=json.loads(m.AUTHOR.read_bytes());author['N']=3
  fake=SimpleNamespace(read_bytes=lambda:json.dumps(author,ensure_ascii=False).encode('utf-8'))
  with patch.object(m,'AUTHOR',fake),self.assertRaises(ValueError):m.build()
 def test_old_payload_anchor_insert_delete_reorder_extra_block_rejected(self):
  for kind in ['payload','insert','delete','reverse','extra','type']:
   p=copy.deepcopy(self.p);b=m.target(p)['cards'][0]['blocks']
   if kind=='payload':b[3]['text']+=' changed'
   elif kind=='insert':b.insert(12,b.pop(13))
   elif kind=='delete':b.pop(3)
   elif kind=='reverse':b[:13]=reversed(b[:13])
   elif kind=='extra':b.append(copy.deepcopy(b[-1]))
   else:b[0]['type']='callout'
   with self.subTest(kind=kind),self.assertRaises(ValueError):m.verify(p)
 def test_other_kp_question_field_source_and_minutes_rejected(self):
  for kind in ['kp','question','source','minute']:
   p=copy.deepcopy(self.p)
   if kind=='kp':m.kps(p)[0]['title']+=' changed'
   elif kind=='question':p['questions'][0]['explanation']+=' changed'
   elif kind=='source':m.target(p)['sourceRefs'][0]['lineStart']+=1
   else:m.target(p)['estimatedMinutes']=11
   with self.subTest(kind=kind),self.assertRaises(ValueError):m.verify(p)
if __name__=='__main__':unittest.main()
