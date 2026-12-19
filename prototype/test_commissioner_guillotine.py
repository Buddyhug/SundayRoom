"""Execute the board's real guillotine JavaScript against synthetic seasons."""
import json
import pathlib
import subprocess
import unittest

TEMPLATE = (pathlib.Path(__file__).resolve().parents[1] / 'tools/commissioner/board.html.in').read_text()
POOL = TEMPLATE.split('function pool(start,through){', 1)[1].split('\nfunction power(){', 1)[0]
BUNDLE = TEMPLATE.split('function bundle(){', 1)[1].split('\n$(\'tv\').onclick', 1)[0]

class GuillotineTest(unittest.TestCase):
    def execute(self, setup, expression):
        source = setup + '\nfunction pool(start,through){' + POOL + '\n' + expression
        return json.loads(subprocess.check_output(['node', '-e', source], text=True))

    def test_winner_never_labeled_chopped_and_ties_stop(self):
        setup = '''const teams=[[1,"A"],[2,"B"],[3,"C"],[4,"D"]];
const name=id=>teams.find(t=>t[0]===id)[1],fmt=x=>(x/100).toFixed(2);
const scores=g=>g; const weeks=[[],[],[{id:1,s:100},{id:2,s:200},{id:3,s:300},{id:4,s:400}],
[{id:1,s:900},{id:2,s:100},{id:3,s:300},{id:4,s:400}],
[{id:1,s:900},{id:2,s:900},{id:3,s:200},{id:4,s:300}]];'''
        board=self.execute(setup, 'console.log(JSON.stringify(pool(3,5)))')
        self.assertTrue(board['lines'][0].startswith('WIN   D'))
        self.assertNotIn('WIN chopped', ' '.join(board['lines']))
        self.assertIn('W3 chopped   A', board['lines'][1])
        tied=self.execute(setup.replace('{id:2,s:200}', '{id:2,s:100}'), 'console.log(JSON.stringify(pool(3,5)))')
        self.assertIn('Review needed', tied['title'])
        self.assertTrue(all('chopped' not in line for line in tied['lines']))

    def test_export_includes_distinct_week_three_and_four(self):
        setup='''const teams=[[1,"A"],[2,"B"]], name=id=>teams.find(t=>t[0]===id)[1], fmt=x=>(x/100).toFixed(2), scores=g=>g;
const weeks=Array.from({length:5},()=>[{id:1,s:100},{id:2,s:200}]);
const lastWeek=5, current={title:"Current",lines:["x"]}, board=(k,w)=>({title:"board"+k,lines:["x"]});
const controls={kind:{selectedIndex:1},start:{value:3},end:{value:5},week:{value:5},allowLedger:{checked:false}};
const $=id=>controls[id];'''
        source=setup+'\nfunction pool(start,through){'+POOL+'\nfunction bundle(){'+BUNDLE+'\nconsole.log(JSON.stringify(bundle()))'
        result=json.loads(subprocess.check_output(['node','-e',source],text=True))
        titles=[page['title'] for page in result['pages']]
        self.assertEqual(1,sum(t.startswith('Guillotine  /  W3') for t in titles))
        self.assertEqual(1,sum(t.startswith('Guillotine  /  W4') for t in titles))

if __name__ == '__main__': unittest.main()
