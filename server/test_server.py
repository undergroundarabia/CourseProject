import server as s, tempfile, unittest
from pathlib import Path
class Family(unittest.TestCase):
    def test_two_devices(self):
        with tempfile.TemporaryDirectory() as d:
            s.DB=Path(d)/'test.db'
            s.init()
            def account(name):
                p=dict(name=name,email=name+'@example.com',password='Test-password')
                s.request('signup',p)
                return s.request('login',p)['token']
            a,b,c=map(account,['alice','bob','chris'])
            s.request('create',{'name':'Дом'},a)
            code=s.request('invite',{},a)
            s.request('join',code,b)
            self.assertRaises(ValueError,s.request,'join',code,c)
            self.assertRaises(ValueError,s.request,'invite',{},b)
            payload=dict(rev=0,data=dict(pantry=[['x',1,34,23456,'alice',1]],shopping=[[2,50,0]],history=[['alice','add','milk',1]]))
            s.request('save',payload,a)
            self.assertEqual(s.request('load',{},b)['data'],payload['data'])
            self.assertTrue(s.request('save',payload,b)['conflict'])
            self.assertNotIn('data',s.request('load',{},c))
            s.request('logout',{},a)
            self.assertRaises(ValueError,s.request,'load',{},a)
if __name__=='__main__':unittest.main()
